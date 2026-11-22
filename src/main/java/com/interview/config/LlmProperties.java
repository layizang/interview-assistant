package com.interview.config;

import jakarta.annotation.PostConstruct;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * LLM 连接配置，对应 application.yml 的 llm.*。
 * key 由部署者通过环境变量 LLM_API_KEY 提供，不写死在仓库里。
 */
@Data
@Component
@ConfigurationProperties(prefix = "llm")
public class LlmProperties {

    /** OpenAI 兼容端点，如 https://api.deepseek.com */
    private String baseUrl;

    private String apiKey;

    private String model;

    private Duration connectTimeout = Duration.ofSeconds(10);

    private Duration readTimeout = Duration.ofSeconds(90);

    /**
     * 启动即校验：缺 key 时不要让用户先答完题、等到评估才报错。
     * 报错信息给出明确的环境变量名，不打印 key 本身。
     */
    @PostConstruct
    void validate() {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "未配置 LLM_API_KEY：请设置环境变量 LLM_API_KEY（或 application.yml 的 llm.api-key）后重启");
        }
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException("未配置 llm.base-url，例如 https://api.deepseek.com");
        }
        if (model == null || model.isBlank()) {
            throw new IllegalStateException("未配置 llm.model，例如 deepseek-flash");
        }
    }
}
