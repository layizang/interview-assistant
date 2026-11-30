package com.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * LLM 调用记录。是功能表不是日志：成本分析、prompt 回归、排障都靠它。
 * request_json 保存完整请求（含 system/user prompt），response_raw 不裁剪。
 */
@Data
@TableName("llm_call_log")
@NoArgsConstructor
@AllArgsConstructor
public class LlmCallLog {

    /** 业务类型：作答评估 */
    public static final String BIZ_EVALUATE_ANSWER = "EVALUATE_ANSWER";
    /** 业务类型：AI 出题（寒假） */
    public static final String BIZ_GENERATE_QUESTION = "GENERATE_QUESTION";
    /** 业务类型：助手聊天 */
    public static final String BIZ_CHAT = "CHAT";
    /** 业务类型：会话归档 */
    public static final String BIZ_ARCHIVE_CONVERSATION = "ARCHIVE_CONVERSATION";

    public static final int STATUS_CALLING = 0;
    public static final int STATUS_SUCCESS = 1;
    public static final int STATUS_FAILED = 2;

    @TableId(type = IdType.AUTO)
    private Long id;

    /** EVALUATE_ANSWER / GENERATE_QUESTION */
    private String bizType;

    /** 关联业务 id，评估链路填 answer.id */
    private Long bizId;

    private Long userId;

    /** 模型名，换模型后便于对比 */
    private String model;

    private String promptVersion;

    /** 完整请求体，含 messages */
    private String requestJson;

    /** 模型原始返回，不裁剪 */
    private String responseRaw;

    private Integer promptTokens;

    private Integer completionTokens;

    /** 金额（元），按部署者配置的单价换算；未知单价时记 0 */
    private BigDecimal cost;

    private Integer latencyMs;

    /** 0调用中 1成功 2失败 */
    private Integer status;

    private String errorMsg;

    private LocalDateTime createTime;
}
