package com.interview.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 评估结果，4.5 的 evaluation、4.6 的 evaluation、4.7 SSE 的 done 共用。
 * aiAnswer 存在 answer 表，其余字段来自 answer_evaluation，组装时两表拼。
 */
@Data
public class AnswerEvaluationVo {

    /** AI 针对本次作答生成的参考回答 */
    private String aiAnswer;

    /** 固定 4 项，顺序 tech / logic / depth / expression */
    private List<EvaluationDimensionVo> dimensions;

    /** 具体缺失点 */
    private List<String> gaps;

    private String nextAction;

    private String promptVersion;

    private LocalDateTime createTime;
}
