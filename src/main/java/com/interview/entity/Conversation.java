package com.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 助手会话。只是对话容器，记忆按用户共享。
 * 物理删除：删会话时消息与归档批次头一并删除，user_memory / user_impression 保留。
 */
@Data
@TableName("conversation")
public class Conversation {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** 首条用户消息的前 20 字，未发消息时为「新对话」 */
    private String title;

    /** 最后一条消息时间，列表排序用 */
    private LocalDateTime lastMessageTime;

    /** 归档水位：已归档到的最后一条消息 id；null 表示从未归档 */
    private Long lastArchivedMessageId;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
