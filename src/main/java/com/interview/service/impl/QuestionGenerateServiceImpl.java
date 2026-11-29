package com.interview.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.interview.auth.UserContext;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.config.AssistantProperties;
import com.interview.config.LlmProperties;
import com.interview.entity.Conversation;
import com.interview.entity.LlmCallLog;
import com.interview.entity.Message;
import com.interview.entity.UserAiProfile;
import com.interview.llm.ChatPrompts;
import com.interview.llm.LlmClient;
import com.interview.llm.LlmResponse;
import com.interview.mapper.ConversationMapper;
import com.interview.mapper.LlmCallLogMapper;
import com.interview.mapper.MessageMapper;
import com.interview.mapper.UserAiProfileMapper;
import com.interview.service.QuestionGenerateService;
import com.interview.vo.QuestionPreviewVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

/**
 * 7.8 基于会话出题。
 *
 * 链路：校验归属 → 取最近 20 条消息 → 拼转录 + 人格 → complete() → 解析校验
 * → 插助手摘要消息（让后续聊天记得出过题）→ 返回预览。
 * 题目本身不落库，用户确认后走 POST /questions。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QuestionGenerateServiceImpl implements QuestionGenerateService {

    private static final String PROMPT_VERSION = "question-v1";
    private static final int HISTORY_LIMIT = 20;

    private static final String QUESTION_SYSTEM = """
            你是用户的 Java 后端面试官。根据下面的对话历史，出一道用户聊到过、值得练的面试题。
            只输出一个 JSON 对象，不要 markdown 代码块，不要 JSON 之外的任何文字。
            结构：{"title":"","content":"","category":"","difficulty":1,"tagNames":[""]}
            要求：
            - title 不超过 30 字
            - content 是题干，100~300 字，有明确考察点
            - category 从 Java / JVM / 并发 / 数据库 / 框架 / 网络 / 其他 里选一个
            - difficulty：1 简单 / 2 中等 / 3 困难
            - tagNames 1~3 个
            - 不要和对话里已经讨论过的题重复
            - 题干和标题保持中性、正式，不要使用人设里的称呼、语气词或调侃
            """;

    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final UserAiProfileMapper userAiProfileMapper;
    private final LlmCallLogMapper llmCallLogMapper;
    private final LlmClient llmClient;
    private final LlmProperties llmProperties;
    private final AssistantProperties assistantProperties;
    private final ChatPersister chatPersister;

    @Override
    public QuestionPreviewVo generate(Long conversationId) {
        // 1. 校验会话归属
        Conversation conversation = conversationMapper.selectById(conversationId);
        if (conversation == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        Long userId = UserContext.require();
        if (!conversation.getUserId().equals(userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "错误的用户");
        }

        // 2. 最近 20 条，倒序查出后反转成正序
        List<Message> messages = messageMapper.selectRecentMessages(conversationId, HISTORY_LIMIT);
        Collections.reverse(messages);
        if (messages.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "会话还没有消息，无法出题");
        }

        // 3. 拼 prompt：人格进 system，对话转录进 user
        UserAiProfile profile = userAiProfileMapper.selectOne(
                new LambdaQueryWrapper<UserAiProfile>().eq(UserAiProfile::getUserId, userId));
        String system = QUESTION_SYSTEM + ChatPrompts.personaBlock(profile)
                + "\n按用户背景选择题目方向。" + "\n";

        StringBuilder transcript = new StringBuilder();
        for (Message m : messages) {
            transcript.append("user".equals(m.getRole()) ? "用户：" : "助手：")
                    .append(m.getContent())
                    .append("\n");
        }
        transcript.append("请据此出一道题。");

        // 4. 先插调用记录 status=0
        LlmCallLog callLog = new LlmCallLog();
        callLog.setBizType(LlmCallLog.BIZ_GENERATE_QUESTION);
        callLog.setBizId(conversationId);
        callLog.setUserId(userId);
        callLog.setModel(llmProperties.getModel());
        callLog.setPromptVersion(PROMPT_VERSION);
        callLog.setRequestJson("");
        callLog.setErrorMsg("");
        callLog.setCost(BigDecimal.ZERO);
        callLog.setStatus(LlmCallLog.STATUS_CALLING);
        llmCallLogMapper.insert(callLog);

        long start = System.currentTimeMillis();
        try {
            LlmResponse response = llmClient.complete(system, transcript.toString());
            long latency = System.currentTimeMillis() - start;

            llmCallLogMapper.update(null, new LambdaUpdateWrapper<LlmCallLog>()
                    .set(LlmCallLog::getRequestJson, response.getRequestJson())
                    .set(LlmCallLog::getResponseRaw, response.getContent())
                    .set(LlmCallLog::getPromptTokens, response.getPromptTokens())
                    .set(LlmCallLog::getCompletionTokens, response.getCompletionTokens())
                    .set(LlmCallLog::getLatencyMs, latency)
                    .set(LlmCallLog::getStatus, LlmCallLog.STATUS_SUCCESS)
                    .eq(LlmCallLog::getId, callLog.getId()));

            QuestionPreviewVo vo = parse(response.getContent());

            // 5. 插一条摘要消息，让后续聊天记得出过题
            String summary = "已为你生成一道题：《" + vo.getTitle() + "》";
            chatPersister.saveAssistantMessage(conversationId, userId, summary,
                    callLog.getId(), PROMPT_VERSION);

            log.info("出题完成 conversationId={} title={} tokens={}+{} latencyMs={}",
                    conversationId, vo.getTitle(), response.getPromptTokens(),
                    response.getCompletionTokens(), latency);
            return vo;
        } catch (RuntimeException e) {
            log.error("出题失败 conversationId={}", conversationId, e);
            llmCallLogMapper.update(null, new LambdaUpdateWrapper<LlmCallLog>()
                    .set(LlmCallLog::getErrorMsg, truncate(e.getMessage(), 500))
                    .set(LlmCallLog::getLatencyMs, System.currentTimeMillis() - start)
                    .set(LlmCallLog::getStatus, LlmCallLog.STATUS_FAILED)
                    .eq(LlmCallLog::getId, callLog.getId()));
            throw e;
        }
    }

    /** 解析 + 契约校验。失败抛 502，已由上层把调用记录标失败。 */
    private QuestionPreviewVo parse(String raw) {
        QuestionPreviewVo vo;
        try {
            vo = JSONUtil.toBean(raw, QuestionPreviewVo.class);
        } catch (Exception e) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "出题结果不是合法 JSON：" + e.getMessage());
        }
        if (vo.getTitle() == null || vo.getTitle().isBlank()
                || vo.getContent() == null || vo.getContent().isBlank()) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "出题结果缺少 title 或 content");
        }
        if (vo.getDifficulty() == null || vo.getDifficulty() < 1 || vo.getDifficulty() > 3) {
            vo.setDifficulty(2);
        }
        if (vo.getTagNames() == null || vo.getTagNames().isEmpty()) {
            vo.setTagNames(List.of("Java"));
        }
        vo.setSource("AI生成");
        return vo;
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
