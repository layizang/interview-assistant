package com.interview.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 用户 LLM 配置的回显。API Key 永远不返回明文，只给掩码。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserLlmConfigVo {

    /** 是否已经配置过（AI 功能是否可用） */
    private boolean configured;

    private String baseUrl;

    private String model;

    /** 形如 sk-****abcd；未配置为空串 */
    private String apiKeyMasked;
}
