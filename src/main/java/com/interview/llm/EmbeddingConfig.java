package com.interview.llm;

/**
 * 用户自己的 embedding 连接信息，来自设置页；和 LlmConfig 一样每次调用传入，不缓存。
 */
public record EmbeddingConfig(String baseUrl, String apiKey, String model) {
}
