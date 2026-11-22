package com.interview.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 一次 LLM 调用的结果。requestJson 用于写 llm_call_log.request_json（不含 API key）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LlmResponse {

    /** 模型输出的完整文本，评估链路里就是整段 JSON 字符串 */
    private String content;

    /** 实际发出的请求体 JSON，便于回溯 prompt */
    private String requestJson;

    private int promptTokens;

    private int completionTokens;

    /** 从发请求到收完的耗时 */
    private long latencyMs;
}
