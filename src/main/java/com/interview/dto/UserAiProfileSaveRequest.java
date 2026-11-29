package com.interview.dto;

import lombok.Data;

/**
 * 保存人格配置请求体（api.md 7.7）。
 * 全量覆盖语义：未传的字段按空串处理，四项全空即「无自定义人格」。
 */
@Data
public class UserAiProfileSaveRequest {

    /** AI 对用户的称呼，≤32 字；与 user.nickname 无关 */
    private String callMe;

    /** 背景 / 目标岗位，≤300 字 */
    private String background;

    /** 语气补充，≤200 字 */
    private String toneExtra;

    /** 人设补充，≤300 字 */
    private String personaExtra;
}
