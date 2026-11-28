package com.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户长期记忆条目。归档产物，用户不可见，只参与检索。
 * category 只有三类：STUDY / PERSONAL / CHAT（情绪并入 CHAT）。
 */
@Data
@TableName("user_memory")
public class UserMemory {

    public static final String CATEGORY_STUDY = "STUDY";
    public static final String CATEGORY_PERSONAL = "PERSONAL";
    public static final String CATEGORY_CHAT = "CHAT";

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** 来源会话，仅溯源；删会话不删记忆 */
    private Long conversationId;

    /** 所属归档批次 */
    private Long archiveId;

    /** STUDY / PERSONAL / CHAT */
    private String category;

    /** 一条可独立检索的记忆，≤1000 字 */
    private String content;

    /** 关键词数组 JSON，如 ["AQS","CLH"] */
    private String keywords;

    private LocalDateTime createTime;
}
