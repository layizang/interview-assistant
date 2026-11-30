package com.interview.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.interview.auth.UserContext;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.entity.Conversation;
import com.interview.entity.LlmCallLog;
import com.interview.entity.Message;
import com.interview.entity.UserAiProfile;
import com.interview.entity.UserImpression;
import com.interview.entity.UserMemory;
import com.interview.llm.ChatPrompts;
import com.interview.llm.LlmClient;
import com.interview.llm.LlmConfig;
import com.interview.llm.LlmResponse;
import com.interview.mapper.ConversationMapper;
import com.interview.mapper.LlmCallLogMapper;
import com.interview.mapper.MessageMapper;
import com.interview.mapper.UserAiProfileMapper;
import com.interview.service.ChatService;
import com.interview.service.UserLlmConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.RejectedExecutionException;

/**
 * 7.5 聊天编排。同步段只做校验和落库，LLM 生成全部在异步线程。
 *
 * 关键约束：
 * - 异步线程不能碰 UserContext（ThreadLocal 不跨线程），userId 在同步段取好传入
 * - 单流锁在所有退出路径释放：正常完成、异常、投递被拒、超时、断开
 * - 助手消息先落库再发 done，保证前端拿到 id 时库里已有记录
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

    /** 最近 10 轮 = 20 条消息 */
    private static final int HISTORY_LIMIT = 20;
    private static final int MAX_CONTENT = 2000;
    private static final long SSE_TIMEOUT_MS = 180_000L;

    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final UserAiProfileMapper userAiProfileMapper;
    private final LlmCallLogMapper llmCallLogMapper;
    private final LlmClient llmClient;
    private final UserLlmConfigService userLlmConfigService;
    private final ChatPersister chatPersister;
    private final ChatStreamGuard chatStreamGuard;
    private final ChatEventSender chatEventSender;
    private final MemoryRetriever memoryRetriever;
    private final ThreadPoolTaskExecutor evaluationExecutor;

    @Override
    public SseEmitter sendMessage(Long conversationId, String content) {
        Conversation conversation = conversationMapper.selectById(conversationId);
        if (conversation == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        Long userId = UserContext.require();
        if (!conversation.getUserId().equals(userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "错误的用户");
        }
        String text = content == null ? "" : content.trim();
        if (text.isEmpty() || text.length() > MAX_CONTENT) {
            throw new BizException(ErrorCode.PARAM_ERROR, "消息长度需在 1~" + MAX_CONTENT + " 字");
        }

        // 建流前就确认用户配置过自己的 API，避免先落用户消息再报错
        LlmConfig llmConfig = userLlmConfigService.require(userId);

        if (!chatStreamGuard.tryAcquire(conversationId)) {
            throw new BizException(ErrorCode.CONFLICT, "该会话正在生成回复，请稍后再试");
        }

        try {
            Message userMessage = chatPersister.saveUserMessage(conversationId, userId, text);
            SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
            emitter.onTimeout(() -> chatStreamGuard.release(conversationId));
            emitter.onError(e -> chatStreamGuard.release(conversationId));
            emitter.onCompletion(() -> chatStreamGuard.release(conversationId));

            try {
                evaluationExecutor.execute(() -> generate(conversationId, userId, emitter, llmConfig));
            } catch (RejectedExecutionException e) {
                // 队列满：接口还没返回，按建流前错误处理
                throw new BizException(ErrorCode.AI_SERVICE_ERROR, "聊天队列已满，请稍后重试");
            }

            // 投递成功后再发 meta，肯定在第一个 chunk 之前
            chatEventSender.sendMeta(emitter, conversationId, userMessage.getId());
            return emitter;
        } catch (RuntimeException e) {
            chatStreamGuard.release(conversationId);
            throw e;
        }
    }

    /** 异步段：拼上下文 → 流式生成 → 落库 → done/error。 */
    private void generate(Long conversationId, Long userId, SseEmitter emitter, LlmConfig llmConfig) {
        Long logId = null;
        long start = System.currentTimeMillis();
        try {
            // 1. 人格 + 画像 + 记忆检索 + 最近 20 条（倒序查出，反转成正序；含刚落库的当前消息）
            UserAiProfile profile = userAiProfileMapper.selectById(userId);
            List<Message> recent = messageMapper.selectRecentMessages(conversationId, HISTORY_LIMIT);
            Collections.reverse(recent);
            String currentQuestion = recent.isEmpty() ? "" : recent.getLast().getContent();

            // 检索失败不影响聊天：降级为「人格 + 最近对话」，记忆层整体置空
            List<UserImpression> impressions = List.of();
            List<UserMemory> memories = List.of();
            try {
                impressions = memoryRetriever.impressions(userId);
                memories = memoryRetriever.memories(userId, currentQuestion);
            } catch (Exception e) {
                log.warn("画像/记忆检索失败，降级为仅人格+最近对话 userId={}", userId, e);
            }

            List<Map<String, String>> messages =
                    ChatPrompts.buildMessages(profile, recent, impressions, memories);

            // 2. 先插调用记录 status=0，失败也能看到"调用中"
            LlmCallLog callLog = new LlmCallLog();
            callLog.setBizType(LlmCallLog.BIZ_CHAT);
            callLog.setBizId(conversationId);
            callLog.setUserId(userId);
            callLog.setModel(llmConfig.model());
            callLog.setPromptVersion(ChatPrompts.PROMPT_VERSION);
            callLog.setRequestJson("");
            callLog.setErrorMsg("");
            callLog.setCost(BigDecimal.ZERO);
            callLog.setStatus(LlmCallLog.STATUS_CALLING);
            llmCallLogMapper.insert(callLog);
            logId = callLog.getId();

            // 3. 边收边推 chunk；客户端断开只影响发送，生成继续
            LlmResponse response = llmClient.streamChat(llmConfig, messages,
                    text -> chatEventSender.sendChunk(emitter, text));
            updateLogSuccess(logId, response, System.currentTimeMillis() - start);

            // 4. 先落库再 done
            Message assistant = chatPersister.saveAssistantMessage(
                    conversationId, userId, response.getContent(),
                    logId, ChatPrompts.PROMPT_VERSION);
            chatEventSender.sendDone(emitter, assistant.getId(), response.getContent());

            log.info("聊天完成 conversationId={} tokens={}+{} latencyMs={}",
                    conversationId, response.getPromptTokens(), response.getCompletionTokens(),
                    response.getLatencyMs());
        } catch (Exception e) {
            log.error("聊天生成失败 conversationId={}", conversationId, e);
            chatEventSender.sendError(emitter, truncate(e.getMessage(), 200));
            if (logId != null) {
                updateLogFailed(logId, e, System.currentTimeMillis() - start);
            }
        } finally {
            chatStreamGuard.release(conversationId);
            chatEventSender.complete(emitter);
        }
    }

    private void updateLogSuccess(Long logId, LlmResponse response, long latencyMs) {
        llmCallLogMapper.update(null, new LambdaUpdateWrapper<LlmCallLog>()
                .set(LlmCallLog::getRequestJson, response.getRequestJson())
                .set(LlmCallLog::getResponseRaw, response.getContent())
                .set(LlmCallLog::getPromptTokens, response.getPromptTokens())
                .set(LlmCallLog::getCompletionTokens, response.getCompletionTokens())
                .set(LlmCallLog::getLatencyMs, latencyMs)
                .set(LlmCallLog::getStatus, LlmCallLog.STATUS_SUCCESS)
                .eq(LlmCallLog::getId, logId));
    }

    private void updateLogFailed(Long logId, Exception e, long latencyMs) {
        llmCallLogMapper.update(null, new LambdaUpdateWrapper<LlmCallLog>()
                .set(LlmCallLog::getErrorMsg, truncate(e.getMessage(), 500))
                .set(LlmCallLog::getLatencyMs, latencyMs)
                .set(LlmCallLog::getStatus, LlmCallLog.STATUS_FAILED)
                .eq(LlmCallLog::getId, logId));
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
