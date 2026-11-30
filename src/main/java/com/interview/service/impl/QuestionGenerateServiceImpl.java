package com.interview.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.interview.auth.UserContext;
import com.interview.common.AnswerStatus;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.common.KeywordExtractor;
import com.interview.config.AssistantProperties;
import com.interview.entity.*;
import com.interview.llm.ChatPrompts;
import com.interview.llm.LlmClient;
import com.interview.llm.LlmConfig;
import com.interview.llm.LlmResponse;
import com.interview.mapper.*;
import com.interview.service.QuestionGenerateService;
import com.interview.service.UserLlmConfigService;
import com.interview.vo.QuestionPreviewVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

    private static final String PROMPT_VERSION = "question-v3";
    private static final int HISTORY_LIMIT = 20;
    /** 出题时最多参考 3 条历史知识片段 */
    private static final int KNOWLEDGE_LIMIT = 3;
    private static final int MAX_QUERY_LENGTH = 300;

    private static final String QUESTION_SYSTEM = """
            根据下面的对话历史，出一道用户聊到过、值得练的面试题。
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
    private final UserKnowledgeMapper userKnowledgeMapper;
    private final LlmCallLogMapper llmCallLogMapper;
    private final LlmClient llmClient;
    private final QuestionMapper questionMapper;
    private final AnswerEvaluationMapper  answerEvaluationMapper;
    private final UserLlmConfigService userLlmConfigService;
    private final AssistantProperties assistantProperties;
    private final ChatPersister chatPersister;
    private final AnswerMapper answerMapper;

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

        // 3. 拼 prompt：人格 + 历史薄弱点进 system，对话转录进 user
        UserAiProfile profile = userAiProfileMapper.selectOne(
                new LambdaQueryWrapper<UserAiProfile>().eq(UserAiProfile::getUserId, userId));
        StringBuilder system = new StringBuilder(QUESTION_SYSTEM)
                .append(ChatPrompts.personaBlock(profile));
        appendKnowledge(system, searchKnowledge(userId, messages));
        system.append("\n按用户背景和上面的薄弱点选择题目方向。\n");

        StringBuilder transcript = new StringBuilder();
        for (Message m : messages) {
            transcript.append("user".equals(m.getRole()) ? "用户：" : "助手：")
                    .append(m.getContent())
                    .append("\n");
        }
        transcript.append("请据此出一道题。");

        LlmConfig llmConfig = userLlmConfigService.require(userId);

        // 4. 先插调用记录 status=0
        LlmCallLog callLog = new LlmCallLog();
        callLog.setBizType(LlmCallLog.BIZ_GENERATE_QUESTION);
        callLog.setBizId(conversationId);
        callLog.setUserId(userId);
        callLog.setModel(llmConfig.model());
        callLog.setPromptVersion(PROMPT_VERSION);
        callLog.setRequestJson("");
        callLog.setErrorMsg("");
        callLog.setCost(BigDecimal.ZERO);
        callLog.setStatus(LlmCallLog.STATUS_CALLING);
        llmCallLogMapper.insert(callLog);

        long start = System.currentTimeMillis();
        try {
            LlmResponse response = llmClient.complete(llmConfig, system.toString(), transcript.toString());
            long latency = System.currentTimeMillis() - start;

            llmCallLogMapper.update(null, new LambdaUpdateWrapper<LlmCallLog>()
                    .set(LlmCallLog::getRequestJson, response.getRequestJson())
                    .set(LlmCallLog::getResponseRaw, response.getContent())
                    .set(LlmCallLog::getPromptTokens, response.getPromptTokens())
                    .set(LlmCallLog::getCompletionTokens, response.getCompletionTokens())
                    .set(LlmCallLog::getLatencyMs, latency)
                    .set(LlmCallLog::getStatus, LlmCallLog.STATUS_SUCCESS)
                    .eq(LlmCallLog::getId, callLog.getId()));

            QuestionPreviewVo vo = parse(response.getContent(), "AI生成");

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

    @Override
    public QuestionPreviewVo followUp(Long id) {
        Answer answer = answerMapper.selectById(id);
        if(answer==null){
            throw new BizException(ErrorCode.NOT_FOUND,"作答不存在");
        }
        Long userId = UserContext.require();
        if(!answer.getUserId().equals(userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "错误的用户");
        }
        if (!Integer.valueOf(AnswerStatus.EVALUATED).equals(answer.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "作答未完成，无法追问");
        }
        Question question = questionMapper.selectById(answer.getQuestionId());
        if (question == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "题目不存在");
        }
        AnswerEvaluation evaluation = answerEvaluationMapper.selectOne(new LambdaQueryWrapper<AnswerEvaluation>()
                .eq(AnswerEvaluation::getAnswerId, answer.getId()));
        if (evaluation == null) {
            throw new BizException(ErrorCode.CONFLICT, "评估结果不存在，请重新评估");
        }
        UserAiProfile userAiProfile = userAiProfileMapper.selectById(userId);
        String system = QUESTION_SYSTEM + ChatPrompts.personaBlock(userAiProfile)
                + "\n这是一次追问练习：针对用户上一题的缺失点出题，不要重复原题。\n";
        String userMessage = buildFollowUpPrompt(question, answer, evaluation);
        LlmConfig llmConfig = userLlmConfigService.require(userId);
        // 4. 先插调用记录 status=0
        LlmCallLog callLog = new LlmCallLog();
        callLog.setBizType(LlmCallLog.BIZ_GENERATE_QUESTION);
        callLog.setBizId(id);
        callLog.setUserId(userId);
        callLog.setModel(llmConfig.model());
        callLog.setPromptVersion(PROMPT_VERSION);
        callLog.setRequestJson("");
        callLog.setErrorMsg("");
        callLog.setCost(BigDecimal.ZERO);
        callLog.setStatus(LlmCallLog.STATUS_CALLING);
        llmCallLogMapper.insert(callLog);
        Long start = System.currentTimeMillis();
        try{
            LlmResponse response = llmClient.complete(llmConfig, system, userMessage);
            long latency = System.currentTimeMillis() - start;
            llmCallLogMapper.update(null, new LambdaUpdateWrapper<LlmCallLog>()
                    .set(LlmCallLog::getRequestJson, response.getRequestJson())
                    .set(LlmCallLog::getResponseRaw, response.getContent())
                    .set(LlmCallLog::getPromptTokens, response.getPromptTokens())
                    .set(LlmCallLog::getCompletionTokens, response.getCompletionTokens())
                    .set(LlmCallLog::getLatencyMs, latency)
                    .set(LlmCallLog::getStatus, LlmCallLog.STATUS_SUCCESS)
                    .eq(LlmCallLog::getId, callLog.getId()));

            QuestionPreviewVo vo = parse(response.getContent(), "AI追问");
            return vo;
        } catch (RuntimeException e) {
            log.error("出题失败 answerId={}", id, e);
            llmCallLogMapper.update(null, new LambdaUpdateWrapper<LlmCallLog>()
                    .set(LlmCallLog::getErrorMsg, truncate(e.getMessage(), 500))
                    .set(LlmCallLog::getLatencyMs, System.currentTimeMillis() - start)
                    .set(LlmCallLog::getStatus, LlmCallLog.STATUS_FAILED)
                    .eq(LlmCallLog::getId, callLog.getId()));
            throw e;
        }
       
    }

    /** 出题用：取最近几条用户消息拼检索词，查该用户的历史知识片段 */
    private List<UserKnowledge> searchKnowledge(Long userId, List<Message> messages) {
        StringBuilder query = new StringBuilder();
        int used = 0;
        for (int i = messages.size() - 1; i >= 0 && used < 3; i--) {
            Message message = messages.get(i);
            if ("user".equals(message.getRole())
                    && message.getContent() != null && !message.getContent().isBlank()) {
                if (!query.isEmpty()) {
                    query.insert(0, " ");
                }
                query.insert(0, message.getContent().strip());
                used++;
            }
        }
        if (query.isEmpty()) {
            return List.of();
        }
        String q = query.length() > MAX_QUERY_LENGTH
                ? query.substring(0, MAX_QUERY_LENGTH) : query.toString();

        // 英文技术词不在 ngram 索引里，先按关键词 LIKE 查，再用全文补
        Map<Long, UserKnowledge> result = new LinkedHashMap<>();
        List<String> keywords = KeywordExtractor.extract(q);
        if (!keywords.isEmpty()) {
            try {
                for (UserKnowledge item : userKnowledgeMapper.searchByKeywords(
                        userId, keywords, KNOWLEDGE_LIMIT)) {
                    result.putIfAbsent(item.getId(), item);
                }
            } catch (Exception e) {
                log.warn("知识片段关键词检索失败，继续全文检索 userId={}", userId, e);
            }
        }
        if (result.size() < KNOWLEDGE_LIMIT) {
            try {
                for (UserKnowledge item : userKnowledgeMapper.search(userId, q, KNOWLEDGE_LIMIT)) {
                    result.putIfAbsent(item.getId(), item);
                }
            } catch (Exception e) {
                log.warn("知识片段全文检索失败 userId={}", userId, e);
            }
        }
        return result.values().stream().limit(KNOWLEDGE_LIMIT).toList();
    }

    private void appendKnowledge(StringBuilder system, List<UserKnowledge> knowledge) {
        if (knowledge == null || knowledge.isEmpty()) {
            return;
        }
        system.append("\n【用户历史作答的薄弱点（只作选题参考，不要直接重复这些原题）】\n");
        for (UserKnowledge item : knowledge) {
            system.append("- ").append(oneLine(truncate(item.getSummary(), 200))).append("\n");
        }
    }

    /** 追问用：只带本题、本次作答、四维与 gaps，不带历史记忆检索 */
    private String buildFollowUpPrompt(Question question, Answer answer, AnswerEvaluation evaluation) {
        StringBuilder sb = new StringBuilder();
        sb.append("【原题】\n").append(question.getTitle()).append("\n\n");
        sb.append("【我的回答】\n").append(answer.getContent()).append("\n\n");
        sb.append("【评估结论】\n")
                .append("技术点覆盖 ").append(evaluation.getTechLevel()).append("/5；")
                .append("逻辑顺序 ").append(evaluation.getLogicLevel()).append("/5；")
                .append("深度 ").append(evaluation.getDepthLevel()).append("/5；")
                .append("表达 ").append(evaluation.getExpressionLevel()).append("/5\n");
        List<String> gaps = parseGaps(evaluation.getGaps());
        if (!gaps.isEmpty()) {
            sb.append("\n【具体缺失】\n");
            for (String gap : gaps) {
                sb.append("- ").append(gap).append("\n");
            }
        }
        if (evaluation.getNextAction() != null && !evaluation.getNextAction().isBlank()) {
            sb.append("\n【下一步改进】\n").append(evaluation.getNextAction().strip()).append("\n");
        }
        sb.append("\n请针对上述缺失出一道追问练习题，不要重复原题。");
        return sb.toString();
    }

    private List<String> parseGaps(String gapsJson) {
        if (gapsJson == null || gapsJson.isBlank()) {
            return List.of();
        }
        try {
            return JSONUtil.toList(gapsJson, String.class);
        } catch (Exception e) {
            log.warn("gaps 解析失败，追问不带缺失点 gaps={}", gapsJson);
            return List.of();
        }
    }

    private String oneLine(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").strip();
    }

    /** 解析 + 契约校验。失败抛 502，已由上层把调用记录标失败。 */
    private QuestionPreviewVo parse(String raw, String source) {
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
        vo.setSource(source);
        return vo;
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
