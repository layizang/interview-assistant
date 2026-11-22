package com.interview.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 4.5 作答详情（含评估） */
@Data
public class AnswerDetailVo {

    private Long id;

    private Long questionId;

    /** 题目标题（question.title），题干正文不回传 */
    private String questionTitle;

    /** 用户作答原文（answer.content），不是题干 */
    private String content;

    /** DRAFT / SUBMITTED / EVALUATED / FAILED */
    private String status;

    private LocalDateTime submitTime;

    /** status != EVALUATED 时为 null */
    private AnswerEvaluationVo evaluation;
}
