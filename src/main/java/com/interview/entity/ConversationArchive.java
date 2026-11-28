package com.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 会话归档批次。一次归档一行，承载水位推进与失败状态。
 * 异步生成：先插 status=0，成功后写 user_memory / user_impression 并推进 conversation 水位。
 */
@Data
@TableName("conversation_archive")
public class ConversationArchive {

    public static final int STATUS_PROCESSING = 0;
    public static final int STATUS_SUCCESS = 1;
    public static final int STATUS_FAILED = 2;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** 来源会话，仅溯源，不建外键 */
    private Long conversationId;

    /** 本次归档的起始消息 id（水位之后第一条） */
    private Long fromMessageId;

    /** 本次归档覆盖到的最后一条消息 id */
    private Long toMessageId;

    /** 写入 user_memory 的条目数 */
    private Integer itemCount;

    /** 0处理中 1成功 2失败 */
    private Integer status;

    private String errorMsg;

    private Long llmCallId;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
