package com.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户 AI 人格配置（1:1，与 user 表分开）。
 * 2026-11-26 删除 tone_mode：不再有预置语气模板，语气由用户描述决定。
 */
@Data
@TableName("user_ai_profile")
public class UserAiProfile {

    @TableId(type = IdType.INPUT)
    private Long userId;

    /** AI 对用户的称呼，≤32 字 */
    private String callMe;

    /** 用户自述背景 / 目标岗位，≤300 字 */
    private String background;

    /** 语气补充，≤200 字 */
    private String toneExtra;

    /** 人设补充，≤300 字 */
    private String personaExtra;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
