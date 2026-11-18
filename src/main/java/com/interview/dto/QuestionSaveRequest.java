package com.interview.dto;

import lombok.Data;

import java.util.List;

/**
 * 新增/修改题目共用请求体。
 * 不直接用 Question 接收：防止前端顺手改 answerCount / status / deleted。
 */
@Data
public class QuestionSaveRequest {

    private String title;

    private String content;

    /** Java / MySQL / Redis / 算法 / 项目 */
    private String category;

    /** 1易 2中 3难 */
    private Integer difficulty;

    private String source;

    /**
     * 标签名列表。
     * 语义约定：null = 不修改标签（PUT 时），空数组 = 清空标签。
     */
    private List<String> tagNames;
}
