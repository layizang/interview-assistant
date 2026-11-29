package com.interview.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * AI 助手上下文配置，对应 application.yml 的 assistant.*。
 * 个人部署工具，由部署者在配置文件里调，不加前端设置页。
 */
@Data
@Component
@ConfigurationProperties(prefix = "assistant")
public class AssistantProperties {

    private Impression impression = new Impression();

    @Data
    public static class Impression {

        /** 收藏画像每次必带，最多这么多条 */
        private int favoriteMax = 20;

        /** 未收藏画像每次请求随机携带条数 */
        private int randomCount = 5;
    }
}
