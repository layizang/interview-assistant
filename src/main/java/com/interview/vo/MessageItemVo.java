package com.interview.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 消息列表项（api.md 7.4）。
 * 只暴露前端需要的字段，llmCallId / promptVersion 属内部信息不返回。
 */
@Data
public class MessageItemVo {

    private Long id;

    /** user / assistant */
    private String role;

    private String content;

    private LocalDateTime createTime;
}
