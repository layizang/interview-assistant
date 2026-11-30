package com.interview.service;

import com.interview.entity.Answer;
import com.interview.entity.Question;
import com.interview.llm.EvaluationResult;

import java.util.List;

/**
 * 用户知识片段（user_knowledge）写入。评估成功后由 EvaluationServiceImpl 调用，
 * best-effort：失败只记日志，不影响评估结果。
 */
public interface KnowledgeService {

    /**
     * 按题目覆盖写一条片段（uk user_id + question_id，重复作答/重新评估自然覆盖）。
     */
    void upsert(Answer answer, Question question, List<String> tags, EvaluationResult result);
}
