package com.interview.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.interview.common.AnswerStatus;
import com.interview.entity.Answer;
import com.interview.entity.AnswerEvaluation;
import com.interview.llm.EvaluationPrompts;
import com.interview.llm.EvaluationResult;
import com.interview.mapper.AnswerEvaluationMapper;
import com.interview.mapper.AnswerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 评估结果的落库。单独成 bean，一是让事务边界显式（短事务，绝不包 LLM 调用），
 * 二是避免 @Transactional 自调用失效（走代理才能生效）。
 */
@Component
@RequiredArgsConstructor
public class EvaluationPersister {

    private final AnswerMapper answerMapper;
    private final AnswerEvaluationMapper evaluationMapper;

    /**
     * 成功落库：answer 回填 ai_answer + status=EVALUATED，evaluation 覆盖写（uk answer_id）。
     * 必须在一个短事务里：两边要么都写成功，要么都回滚。
     */
    @Transactional(rollbackFor = Exception.class)
    public AnswerEvaluation saveSuccess(Long answerId, EvaluationResult result, Long llmCallId, String rawResult) {
        LocalDateTime now = LocalDateTime.now();

        AnswerEvaluation evaluation = evaluationMapper.selectOne(
                new LambdaQueryWrapper<AnswerEvaluation>().eq(AnswerEvaluation::getAnswerId, answerId));
        if (evaluation == null) {
            evaluation = new AnswerEvaluation();
            evaluation.setAnswerId(answerId);
        }
        evaluation.setLlmCallId(llmCallId);
        evaluation.setTechLevel(result.getDimensions().get("tech").getLevel());
        evaluation.setLogicLevel(result.getDimensions().get("logic").getLevel());
        evaluation.setDepthLevel(result.getDimensions().get("depth").getLevel());
        evaluation.setExpressionLevel(result.getDimensions().get("expression").getLevel());
        evaluation.setGaps(JSONUtil.toJsonStr(result.getGaps()));
        evaluation.setNextAction(result.getNextAction() == null ? "" : result.getNextAction());
        evaluation.setRawResult(rawResult);
        evaluation.setPromptVersion(EvaluationPrompts.PROMPT_VERSION);
        evaluation.setCreateTime(now);

        if (evaluation.getId() == null) {
            evaluationMapper.insert(evaluation);
        } else {
            evaluationMapper.updateById(evaluation);
        }

        answerMapper.update(null, new LambdaUpdateWrapper<Answer>()
                .set(Answer::getStatus, AnswerStatus.EVALUATED)
                .set(Answer::getAiAnswer, result.getText())
                .set(Answer::getEvaluateTime, now)
                .eq(Answer::getId, answerId));
        return evaluation;
    }

    /** 失败落库：只改状态，不动已提交的原文 */
    @Transactional(rollbackFor = Exception.class)
    public void markFailed(Long answerId) {
        answerMapper.update(null, new LambdaUpdateWrapper<Answer>()
                .set(Answer::getStatus, AnswerStatus.FAILED)
                .set(Answer::getEvaluateTime, LocalDateTime.now())
                .eq(Answer::getId, answerId));
    }
}
