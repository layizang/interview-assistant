package com.interview.llm;

/**
 * 一次调用使用的 LLM 连接信息。由 UserLlmConfigService 按当前用户解密生成。
 * 只在调用栈内传递，不落库、不打日志。
 */
public record LlmConfig(String baseUrl, String apiKey, String model) {
}
