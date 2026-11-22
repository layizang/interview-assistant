package com.interview.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * 解析后的评估结果，对应 docs/eval-contract.md 2.2 的答题 payload。
 * dimensions 的 key 固定为 tech / logic / depth / expression。
 */
@Data
public class EvaluationResult {

    /** 必须为 EVALUATE_ANSWER */
    private String type;

    /** 参考答案正文，落 answer.ai_answer */
    private String text;

    /** 预留的口语化回应，v1 恒为空 */
    private String chat;

    private Map<String, Dimension> dimensions;

    private List<String> gaps;

    private String nextAction;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Dimension {

        /** 1~5 */
        private int level;

        private String comment;
    }
}
