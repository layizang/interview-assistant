package com.interview.dto;

import lombok.Data;

/**
 * 创建草稿 / 修改草稿共用的请求体。
 * 创建时 questionId 必填；修改时只取 content，questionId 忽略（题目不允许改）。
 */
@Data
public class AnswerSaveRequest {

    /** 指向 question.id，仅创建时使用 */
    private Long questionId;

    /** 用户作答原文，落到 answer.content（不是题干） */
    private String content;
}
