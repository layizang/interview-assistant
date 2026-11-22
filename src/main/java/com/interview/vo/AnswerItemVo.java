package com.interview.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 4.4 我的作答列表项 */
@Data
public class AnswerItemVo {

    private Long id;

    /** 题目 id（answer.question_id → question.id） */
    private Long questionId;

    /** 题目标题（question.title），题干正文不回传 */
    private String questionTitle;

    /** DRAFT / SUBMITTED / EVALUATED / FAILED */
    private String status;

    private Integer wordCount;

    /** 草稿为 null */
    private LocalDateTime submitTime;

    /** 四维分数均值；未出评为 null */
    private BigDecimal avgScore;

    /** 深度维度分；未出评为 null */
    private Integer depthLevel;
}
