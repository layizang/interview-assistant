package com.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 助手消息。assistant 消息生成成功后才插入，失败只留用户消息。
 */
@Data
@TableName("message")
public class Message {

    public static final String ROLE_USER = "user";
    public static final String ROLE_ASSISTANT = "assistant";

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long conversationId;

    /** 冗余 user_id，便于越权校验与按用户清理 */
    private Long userId;

    /** user / assistant */
    private String role;

    private String content;

    /** assistant 消息对应的 llm_call_log.id */
    private Long llmCallId;

    /** assistant 消息产出所用 prompt 版本 */
    private String promptVersion;

    private LocalDateTime createTime;
}
