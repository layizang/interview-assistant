package com.interview.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 4.3 提交 / 4.8 重新评估 的响应。
 * 4.3 带 submitTime（首次提交时间）；4.8 文档只要求 id + status，submitTime 可空。
 */
@Data
public class AnswerStatusVo {

    private Long id;

    private String status;

    private LocalDateTime submitTime;
}
