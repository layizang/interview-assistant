package com.interview.service;

public interface EvaluationService {

    /**
     * 投递一次异步评估。调用方保证 answer 当前是 SUBMITTED；
     * 重复投递由异步任务里的状态检查兜底。
     */
    void evaluateAsync(Long answerId);
}
