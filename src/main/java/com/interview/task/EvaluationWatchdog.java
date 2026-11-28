package com.interview.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.interview.common.AnswerStatus;
import com.interview.entity.Answer;
import com.interview.entity.LlmCallLog;
import com.interview.mapper.AnswerMapper;
import com.interview.mapper.LlmCallLogMapper;
import com.interview.service.impl.EvaluationPersister;
import com.interview.service.impl.EvaluationStreamHub;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 评估看门狗：兜「任务压根没跑起来」的情况。
 *
 * 正常失败由 {@link com.interview.service.impl.EvaluationServiceImpl#run(Long)} 的 catch 处理，
 * 但下列情况没有任何线程会再碰这条 answer，状态会永远停在 SUBMITTED：
 * - 投递后进程重启 / 崩溃，内存里的任务丢失
 * - 投递逻辑上线前提交的历史作答
 * - 线程池关服等待超时，任务没跑完就退出
 *
 * 每 60 秒扫一次：超过 {@link #STALE_MINUTES} 分钟仍是 SUBMITTED 的标记为 FAILED，
 * 用户可在详情页点「重新评估」走 4.8 恢复。
 *
 * 有活跃 Session 的跳过，避免误杀正在跑的评估。正常一次评估受 LLM 读超时 90 秒约束，
 * 远低于阈值；能超过 5 分钟的只可能是任务丢失。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EvaluationWatchdog {

    /** 超过这个时长仍未出结果，视为任务丢失 */
    static final int STALE_MINUTES = 5;

    private final AnswerMapper answerMapper;
    private final LlmCallLogMapper llmCallLogMapper;
    private final EvaluationPersister persister;
    private final EvaluationStreamHub streamHub;

    @Scheduled(fixedDelayString = "${evaluation.watchdog.fixed-delay-ms:60000}",
            initialDelayString = "${evaluation.watchdog.initial-delay-ms:60000}")
    public void failStaleSubmitted() {
        LocalDateTime deadline = LocalDateTime.now().minusMinutes(STALE_MINUTES);
        List<Answer> stale = answerMapper.selectList(new LambdaQueryWrapper<Answer>()
                .select(Answer::getId)
                .eq(Answer::getStatus, AnswerStatus.SUBMITTED)
                .and(w -> w.lt(Answer::getSubmitTime, deadline)
                        .or()
                        .isNull(Answer::getSubmitTime)));

        for (Answer answer : stale) {
            Long answerId = answer.getId();
            if (streamHub.hasSession(answerId)) {
                // 进程内还有对应会话，说明任务在跑，交给正常流程收尾
                continue;
            }
            try {
                persister.markFailed(answerId);
                failCallingLogs(answerId);
                log.warn("评估看门狗：作答 {} 超时未出结果，已标记 FAILED", answerId);
            } catch (Exception e) {
                log.error("评估看门狗处理失败 answerId={}", answerId, e);
            }
        }
    }

    /** 同一次作答可能有多条调用记录（重试/重新评估），只关掉仍停留在「调用中」的 */
    private void failCallingLogs(Long answerId) {
        llmCallLogMapper.update(null, new LambdaUpdateWrapper<LlmCallLog>()
                .set(LlmCallLog::getStatus, LlmCallLog.STATUS_FAILED)
                .set(LlmCallLog::getErrorMsg, "评估任务未执行或已丢失（看门狗标记）")
                .eq(LlmCallLog::getBizType, LlmCallLog.BIZ_EVALUATE_ANSWER)
                .eq(LlmCallLog::getBizId, answerId)
                .eq(LlmCallLog::getStatus, LlmCallLog.STATUS_CALLING));
    }
}
