package com.interview.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * embedding 服务配置，对应 application.yml 的 embedding.*。
 *
 * DeepSeek 没有 embedding 接口，需要单独配置 OpenAI 兼容服务（OpenAI / 通义 / SiliconFlow / 本地 Ollama）。
 * 不配置时 enabled=false：画像匹配退回 trait 精确 + bigram，归档不受影响。
 */
@Data
@Component
@ConfigurationProperties(prefix = "embedding")
public class EmbeddingProperties {

    private boolean enabled = false;

    /** 例如 https://api.openai.com/v1；本地 Ollama 形如 http://127.0.0.1:11434/v1 */
    private String baseUrl = "";

    private String apiKey = "";

    /** 例如 text-embedding-3-small / bge-m3 */
    private String model = "";

    /** 期望维度；0 表示不校验，按服务返回为准 */
    private int dimension = 0;

    /** 单次请求最多带多少条文本 */
    private int batchSize = 32;

    private Duration connectTimeout = Duration.ofSeconds(5);

    private Duration readTimeout = Duration.ofSeconds(30);
}
