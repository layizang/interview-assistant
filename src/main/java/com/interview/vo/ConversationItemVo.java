package com.interview.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 会话列表项 / 新建会话响应（api.md 7.1、7.2）。
 * archiveStatus 由 SQL 一次带出，取该会话最近一次归档批次的状态。
 */
@Data
public class ConversationItemVo {

    private Long id;

    private String title;

    /** conversation.last_message_time，没有消息时为 null */
    private LocalDateTime lastMessageTime;

    /** NONE / PROCESSING / SUCCESS / FAILED（7.2 新建时固定 NONE） */
    private String archiveStatus;
}
