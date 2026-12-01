package com.interview.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.interview.auth.UserContext;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.config.AssistantProperties;
import com.interview.entity.*;
import com.interview.llm.*;
import com.interview.mapper.*;
import com.interview.service.ArchiveService;
import com.interview.service.UserEmbeddingConfigService;
import com.interview.service.UserLlmConfigService;
import com.interview.vo.ArchiveResultVo;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;

@Slf4j
@Service
@AllArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class ArchiveServiceImpl extends ServiceImpl<ConversationArchiveMapper, ConversationArchive> implements ArchiveService {

    private static final int MAX_ERROR_MSG = 500;
    /** 少于 3 轮（6 条消息）不产画像，避免一两句话就被下判断 */
    private static final int MIN_MESSAGES_FOR_IMPRESSION = 6;
    /** 带进 prompt 的已有判断条数，只用于防重复 */
    private static final int EXISTING_IMPRESSION_LIMIT = 20;

    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final ArchiveGuard archiveGuard;
    private final UserAiProfileMapper userAiProfileMapper;
    private final UserImpressionMapper userImpressionMapper;
    private final ThreadPoolTaskExecutor archiveExecutor;
    private final LlmCallLogMapper llmCallLogMapper;
    private final UserLlmConfigService userLlmConfigService;
    private final LlmClient llmClient;
    private final ArchivePersister archivePersister;
    private final ImpressionMatcher impressionMatcher;
    private final AssistantProperties assistantProperties;
    private final UserEmbeddingConfigService userEmbeddingConfigService;
    private final EmbeddingClient embeddingClient;

    @Override
    public ArchiveResultVo archive(Long id) {
        Conversation conversation = conversationMapper.selectById(id);
        if (conversation == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        Long userId = UserContext.require();
        if (!conversation.getUserId().equals(userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "错误的用户");
        }
        // 未配置 API 时直接 400，不建批次
        userLlmConfigService.require(userId);
        ConversationArchive one = getOne(new LambdaQueryWrapper<ConversationArchive>()
                .eq(ConversationArchive::getConversationId, id)
                .eq(ConversationArchive::getStatus, ConversationArchive.STATUS_PROCESSING));
        if (one != null) {
            throw new BizException(ErrorCode.CONFLICT, "正在处理中");
        }
        List<Message> messages = messageMapper.selectMessagesAfter(id, conversation.getLastArchivedMessageId());
        if (messages == null || messages.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "没有未归档的消息");
        }
        boolean success = archiveGuard.tryAcquire(id);
        if (!success) {
            throw new BizException(ErrorCode.CONFLICT, "请勿重复提交");
        }

        // 旧水位必须在同步段取，作为异步落库的条件更新前提
        Long expectedWatermark = conversation.getLastArchivedMessageId();
        ConversationArchive cv = new ConversationArchive();
        cv.setConversationId(id);
        cv.setUserId(userId);
        cv.setStatus(ConversationArchive.STATUS_PROCESSING);
        cv.setFromMessageId(messages.getFirst().getId());
        cv.setToMessageId(messages.getLast().getId());
        save(cv);

        Long archiveId = cv.getId();
        Long toMessageId = cv.getToMessageId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    archiveExecutor.execute(() -> task(messages, userId, archiveId, id,
                            expectedWatermark, toMessageId));
                } catch (RejectedExecutionException e) {
                    log.warn("归档线程池已满，批次直接标记失败 archiveId={}", archiveId);
                    archiveGuard.release(id);
                    update(new LambdaUpdateWrapper<ConversationArchive>()
                            .eq(ConversationArchive::getId, archiveId)
                            .eq(ConversationArchive::getStatus, ConversationArchive.STATUS_PROCESSING)
                            .set(ConversationArchive::getStatus, ConversationArchive.STATUS_FAILED)
                            .set(ConversationArchive::getErrorMsg, "归档任务繁忙，请稍后重试"));
                }
            }

            /** 事务没提交成功（save 失败/回滚）时 afterCommit 不会执行，锁在这里兜底释放 */
            @Override
            public void afterCompletion(int status) {
                if (status != TransactionSynchronization.STATUS_COMMITTED) {
                    archiveGuard.release(id);
                }
            }
        });

        return new ArchiveResultVo(archiveId, "PROCESSING");
    }

    /**
     * 异步归档：一次非流式调用整理记忆，成功后一个短事务落库。
     * 整个方法体都在 try 内，任何异常都要走到 finally 释放会话锁。
     */
    public void task(List<Message> messages, Long userId, Long archiveId, Long conversationId,
                     Long expectedWatermark, Long toMessageId) {
        LlmCallLog callLog = new LlmCallLog();
        callLog.setBizType(LlmCallLog.BIZ_ARCHIVE_CONVERSATION);
        callLog.setBizId(archiveId);
        callLog.setUserId(userId);
        callLog.setPromptVersion(ArchivePrompts.PROMPT_VERSION);
        callLog.setRequestJson("");
        callLog.setErrorMsg("");
        callLog.setCost(BigDecimal.ZERO);
        callLog.setStatus(LlmCallLog.STATUS_CALLING);

        long start = System.currentTimeMillis();
        // 整个任务体都在 try 内：调用日志插入失败也要走 finally 释放锁
        try {
            LlmConfig llmConfig = userLlmConfigService.require(userId);
            callLog.setModel(llmConfig.model());
            llmCallLogMapper.insert(callLog);

            List<UserImpression> existingImpressions = userImpressionMapper.selectList(
                    new LambdaQueryWrapper<UserImpression>()
                            .eq(UserImpression::getUserId, userId)
                            .orderByDesc(UserImpression::getLastSeenTime)
                            .orderByDesc(UserImpression::getId)
                            .last("LIMIT " + EXISTING_IMPRESSION_LIMIT));
            int confirmCount = Math.max(1, assistantProperties.getImpression().getConfirmCount());
            String userMessage = ArchivePrompts.buildUserPrompt(messages, existingImpressions, confirmCount);
            UserAiProfile userAiProfile = userAiProfileMapper.selectOne(new LambdaQueryWrapper<UserAiProfile>()
                    .eq(UserAiProfile::getUserId, userId));
            String person = userAiProfile == null || userAiProfile.getPersonaExtra() == null
                    ? "" : userAiProfile.getPersonaExtra().trim();
            String system = person.isEmpty()
                    ? ArchivePrompts.SYSTEM
                    : person + "\n\n" + ArchivePrompts.SYSTEM;

            LlmResponse response = llmClient.complete(llmConfig, system, userMessage);
            long latency = System.currentTimeMillis() - start;

            ArchiveResult parse = ArchiveParser.parse(response.getContent());
            // 短对话硬性不产画像，不依赖模型是否听话
            if (messages.size() < MIN_MESSAGES_FOR_IMPRESSION) {
                parse.setImpressions(List.of());
            }
            // 匹配要调 embedding，放在落库事务之外；落库只做短事务的累加/晋升/插入
            List<ImpressionMatcher.Decision> impressions =
                    impressionMatcher.match(userId, parse.getImpressions());
            // 记忆条目也做向量：写入时算一次，检索时直接比较
            float[][] itemVectors = null;
            String itemVectorsModel = null;
            EmbeddingConfig embeddingConfig = userEmbeddingConfigService.find(userId);
            if (embeddingClient.available(embeddingConfig) && !parse.getItems().isEmpty()) {
                try {
                    List<String> texts = parse.getItems().stream()
                            .map(item -> truncate(item.getContent(), 500))
                            .toList();
                    itemVectors = embeddingClient.embed(embeddingConfig, texts)
                            .toArray(new float[0][]);
                    itemVectorsModel = embeddingConfig.model();
                } catch (Exception e) {
                    log.warn("记忆向量生成失败，先落库不带向量 archiveId={}：{}",
                            archiveId, e.getMessage());
                }
            }
            archivePersister.saveSuccess(archiveId, userId, conversationId,
                    expectedWatermark, toMessageId, callLog.getId(), parse, impressions,
                    itemVectors, itemVectorsModel);

            // 批次和记忆已经提交，这一步失败不改变归档结果，只影响调用记录
            try {
                llmCallLogMapper.update(null, new LambdaUpdateWrapper<LlmCallLog>()
                        .eq(LlmCallLog::getId, callLog.getId())
                        .set(LlmCallLog::getStatus, LlmCallLog.STATUS_SUCCESS)
                        .set(LlmCallLog::getRequestJson, response.getRequestJson())
                        .set(LlmCallLog::getResponseRaw, response.getContent())
                        .set(LlmCallLog::getPromptTokens, response.getPromptTokens())
                        .set(LlmCallLog::getCompletionTokens, response.getCompletionTokens())
                        .set(LlmCallLog::getLatencyMs, latency));
            } catch (Exception e) {
                log.warn("归档成功但调用日志更新失败 archiveId={}", archiveId, e);
            }

            log.info("归档完成 archiveId={} conversationId={} items={} latencyMs={}",
                    archiveId, conversationId, parse.getItems().size(), latency);
        } catch (Exception e) {
            log.error("归档失败 archiveId={} conversationId={}", archiveId, conversationId, e);
            try {
                archivePersister.markFailed(archiveId, e.getMessage());
            } catch (Exception ex) {
                log.error("归档失败状态写入失败 archiveId={}", archiveId, ex);
            }
            if (callLog.getId() != null) {
                try {
                    llmCallLogMapper.update(null, new LambdaUpdateWrapper<LlmCallLog>()
                            .eq(LlmCallLog::getId, callLog.getId())
                            .set(LlmCallLog::getStatus, LlmCallLog.STATUS_FAILED)
                            .set(LlmCallLog::getErrorMsg, truncate(e.getMessage(), MAX_ERROR_MSG))
                            .set(LlmCallLog::getLatencyMs, System.currentTimeMillis() - start));
                } catch (Exception ex) {
                    log.error("归档失败日志写入失败 archiveId={}", archiveId, ex);
                }
            }
            throw e;
        } finally {
            archiveGuard.release(conversationId);
        }
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
