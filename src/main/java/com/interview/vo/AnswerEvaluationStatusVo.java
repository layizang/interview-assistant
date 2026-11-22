package com.interview.vo;

import lombok.Data;

/** 4.6 评估结果轮询：status 在顶层，未出评时 evaluation 为 null */
@Data
public class AnswerEvaluationStatusVo {

    /** DRAFT / SUBMITTED / EVALUATED / FAILED */
    private String status;

    private AnswerEvaluationVo evaluation;
}
