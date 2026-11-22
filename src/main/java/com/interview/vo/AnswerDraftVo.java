package com.interview.vo;

import lombok.Data;

/** 4.1 创建草稿 / 4.2 修改草稿 的响应 */
@Data
public class AnswerDraftVo {

    private Long id;

    /** 题目 id（question.id） */
    private Long questionId;

    /** 用户作答原文（answer.content） */
    private String content;

    /** DRAFT / SUBMITTED / EVALUATED / FAILED */
    private String status;
}
