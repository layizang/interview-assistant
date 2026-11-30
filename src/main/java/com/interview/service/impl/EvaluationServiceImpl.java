package com.interview.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.interview.common.AnswerStatus;
import com.interview.entity.Answer;
import com.interview.entity.AnswerEvaluation;
import com.interview.entity.LlmCallLog;
import com.interview.entity.Question;
import com.interview.entity.UserAiProfile;
import com.interview.llm.EvaluationParser;
import com.interview.llm.EvaluationPrompts;
import com.interview.llm.EvaluationResult;
import com.interview.llm.LlmClient;
import com.interview.llm.LlmConfig;
import com.interview.llm.LlmResponse;
import com.interview.llm.TextFieldExtractor;
import com.interview.mapper.AnswerMapper;
import com.interview.mapper.LlmCallLogMapper;
import com.interview.mapper.QuestionMapper;
import com.interview.mapper.TagMapper;
import com.interview.mapper.UserAiProfileMapper;
import com.interview.service.EvaluationService;
import com.interview.service.KnowledgeService;
import com.interview.service.UserLlmConfigService;
import com.interview.vo.QuestionTagRow;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;

/**
 * 评估链路编排。设计约束：
 * - LLM 调用不能放在数据库事务里（慢 IO 会长时间占着连接和行锁）
 * - 任务必须在 submit 的事务提交后再投递，否则异步线程可能读不到 SUBMITTED
 * - 每个请求先插 llm_call_log(status=0)，结束后更新为 1/2，崩溃也能看到"调用中"
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EvaluationServiceImpl implements EvaluationService {

    private final AnswerMapper answerMapper;
    private final QuestionMapper questionMapper;
    private final TagMapper tagMapper;
    private final LlmCallLogMapper llmCallLogMapper;
    private final UserAiProfileMapper userAiProfileMapper;
    private final LlmClient llmClient;
    private final EvaluationPersister persister;
    private final KnowledgeService knowledgeService;
    private final UserLlmConfigService userLlmConfigService;
    private final ThreadPoolTaskExecutor evaluationExecutor;
    private final EvaluationStreamHub streamHub;
    private final EvaluationVoAssembler voAssembler;

    @Override
    public void evaluateAsync(Long answerId) {
        // 先把会话建好：SSE 可能比线程池任务先连上来
        streamHub.create(answerId);
        try {
            // 投递到这里就返回，真正的活在 eval- 线程里跑
            evaluationExecutor.execute(() -> run(answerId));
        } catch (RejectedExecutionException e) {
            // 队列满：不能让提交接口 500，把作答标记失败，用户可用 4.8 重试
            log.error("评估任务投递失败，线程池队列已满 answerId={}", answerId, e);
            persister.markFailed(answerId);
            streamHub.fail(answerId, "评估队列已满，请稍后重试");
        }
    }

    private void run(Long answerId) {
        long start = System.currentTimeMillis();
        Long logId = null;
        try {
            // a. 幂等：只有 SUBMITTED 才评估，重复投递直接退出
            Answer answer = answerMapper.selectById(answerId);
            if (answer == null || answer.getStatus() == null
                    || answer.getStatus() != AnswerStatus.SUBMITTED) {
                streamHub.fail(answerId, "评估任务未在运行，请重新评估");
                return;
            }

            // b. 题目被删/下架时无法组装 prompt，按失败处理，不能永远停在 SUBMITTED
            Question question = questionMapper.selectById(answer.getQuestionId());
            if (question == null || question.getTitle() == null) {
                log.warn("评估失败：题目不存在 answerId={} questionId={}", answerId, answer.getQuestionId());
                persister.markFailed(answerId);
                streamHub.fail(answerId, "题目不存在，无法评估");
                return;
            }

            // c. 标签只用于补充上下文，查不到就是空列表
            List<String> tags = tagMapper.selectTagsByQuestionIds(List.of(question.getId()))
                    .stream()
                    .map(QuestionTagRow::getName)
                    .toList();
            String userPrompt = EvaluationPrompts.buildUserPrompt(
                    question.getTitle(), tags, answer.getContent());

            // c2. 自己的 LLM 配置 + 人格。异步线程不能用 UserContext，按 answer.userId 取
            LlmConfig llmConfig = userLlmConfigService.require(answer.getUserId());
            UserAiProfile profile = userAiProfileMapper.selectById(answer.getUserId());

            // d. 先插调用记录 status=0，requestJson 等响应回来再补
            LlmCallLog callLog = new LlmCallLog();
            callLog.setBizType(LlmCallLog.BIZ_EVALUATE_ANSWER);
            callLog.setBizId(answerId);
            callLog.setUserId(answer.getUserId());
            callLog.setModel(llmConfig.model());
            callLog.setPromptVersion(EvaluationPrompts.PROMPT_VERSION);
            callLog.setRequestJson("");
            callLog.setErrorMsg("");
            callLog.setCost(BigDecimal.ZERO);
            callLog.setStatus(LlmCallLog.STATUS_CALLING);
            llmCallLogMapper.insert(callLog);
            logId = callLog.getId();

            // e. 慢 IO，不在事务里。边收边把 "text" 字段的增量推给 SSE
            TextFieldExtractor extractor = new TextFieldExtractor(
                    text -> streamHub.publish(answerId, text));
            LlmResponse response = llmClient.stream(llmConfig,
                    EvaluationPrompts.buildSystem(profile), userPrompt, extractor::accept);

            // f. 回填调用记录
            updateLogSuccess(logId, response, System.currentTimeMillis() - start);

            // g. 解析 + 短事务落库
            EvaluationResult result = EvaluationParser.parse(response.getContent());
            AnswerEvaluation saved = persister.saveSuccess(answerId, result, logId, response.getContent());
            // 知识片段 best-effort：失败只记 warn，不影响已完成的评估
            knowledgeService.upsert(answer, question, tags, result);
            answer.setAiAnswer(result.getText());
            streamHub.complete(answerId, voAssembler.toVo(answer, saved));

            log.info("评估完成 answerId={} tokens={}+{} latencyMs={}",
                    answerId, response.getPromptTokens(), response.getCompletionTokens(),
                    response.getLatencyMs());
        } catch (Exception e) {
            // h. 任何异常都落 FAILED，并把原因写进调用记录，避免状态卡死
            log.error("评估失败 answerId={}", answerId, e);
            persister.markFailed(answerId);
            streamHub.fail(answerId, truncate(e.getMessage(), 200));
            if (logId != null) {
                updateLogFailed(logId, e, System.currentTimeMillis() - start);
            }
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
