package com.interview.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.interview.entity.ConversationArchive;
import com.interview.entity.LlmCallLog;
import com.interview.mapper.ConversationArchiveMapper;
import com.interview.mapper.LlmCallLogMapper;
import com.interview.service.impl.ArchiveGuard;
import com.interview.service.impl.ArchivePersister;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 归档看门狗：兜「归档任务压根没跑完」的情况。
 *
 * 正常失败由 ArchiveServiceImpl.task 的 catch 处理；任务丢失（进程重启、
 * 线程池异常、任务投递后崩溃）会让批次永远停在 PROCESSING，会话锁也泄漏。
 * 每 60 秒扫一次，超过 stale-minutes（默认 10 分钟）仍是处理中的批次：
 * 标 FAILED、写错误信息、释放会话锁、关掉仍停在「调用中」的 llm_call_log。
 *
 * 归档是 90 秒读超时的非流式调用，超过 10 分钟的不可能是活任务，
 * 因此不跳过正在生成中的会话，避免锁永久泄漏。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ArchiveWatchdog {

    private final ConversationArchiveMapper archiveMapper;
    private final LlmCallLogMapper llmCallLogMapper;
    private final ArchivePersister archivePersister;
    private final ArchiveGuard archiveGuard;

    @Value("${assistant.archive.watchdog.stale-minutes:10}")
    private long staleMinutes;

    @Scheduled(fixedDelayString = "${assistant.archive.watchdog.fixed-delay-ms:60000}",
            initialDelayString = "${assistant.archive.watchdog.initial-delay-ms:60000}")
    public void failStaleArchives() {
        LocalDateTime deadline = LocalDateTime.now().minusMinutes(staleMinutes);
        List<ConversationArchive> stale = archiveMapper.selectList(
                new LambdaQueryWrapper<ConversationArchive>()
                        .select(ConversationArchive::getId,
                                ConversationArchive::getConversationId,
                                ConversationArchive::getCreateTime)
                        .eq(ConversationArchive::getStatus, ConversationArchive.STATUS_PROCESSING)
                        .lt(ConversationArchive::getCreateTime, deadline));

        for (ConversationArchive archive : stale) {
            try {
                archivePersister.markFailed(archive.getId(),
                        "归档任务超时未完成（看门狗标记），可重新归档");
                failCallingLogs(archive.getId());
                archiveGuard.release(archive.getConversationId());
                log.warn("归档看门狗：批次 {} 超时未完成，已标记 FAILED", archive.getId());
            } catch (Exception e) {
                log.error("归档看门狗处理失败 archiveId={}", archive.getId(), e);
            }
        }
    }

    /** 只关掉仍停留在「调用中」的记录，成功/失败的不动 */
    private void failCallingLogs(Long archiveId) {
        llmCallLogMapper.update(null, new LambdaUpdateWrapper<LlmCallLog>()
                .set(LlmCallLog::getStatus, LlmCallLog.STATUS_FAILED)
                .set(LlmCallLog::getErrorMsg, "归档任务未执行或已丢失（看门狗标记）")
                .eq(LlmCallLog::getBizType, LlmCallLog.BIZ_ARCHIVE_CONVERSATION)
                .eq(LlmCallLog::getBizId, archiveId)
                .eq(LlmCallLog::getStatus, LlmCallLog.STATUS_CALLING));
    }
}
