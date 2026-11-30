package com.interview.dto;

import lombok.Data;

/**
 * 保存/测试用户 LLM 配置。apiKey 留空表示沿用已保存的 key（仅限已有配置时）。
 */
@Data
public class UserLlmConfigSaveRequest {

    /** OpenAI 兼容端点，如 https://api.deepseek.com */
    private String baseUrl;

    /** API Key；编辑时留空表示不修改 */
    private String apiKey;

    /** 模型名，如 deepseek-flash */
    private String model;
}
