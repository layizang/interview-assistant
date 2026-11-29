package com.interview.vo;

import lombok.Data;

import java.util.List;

/**
 * 7.8 题目预览（未入库）。用户确认后前端走 POST /questions 保存。
 */
@Data
public class QuestionPreviewVo {

    private String title;

    private String content;

    private String category;

    /** 1 简单 / 2 中等 / 3 困难 */
    private Integer difficulty;

    private List<String> tagNames;

    /** AI生成 / AI追问 */
    private String source;
}
