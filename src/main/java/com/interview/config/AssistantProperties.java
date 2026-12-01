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

    private Memory memory = new Memory();

    @Data
    public static class Memory {

        /** 向量检索的最低余弦相似度，低于它的记忆不带进上下文 */
        private double minScore = 0.35;

        /** 一次最多扫描多少条记忆做向量比较 */
        private int scanLimit = 500;
    }

    @Data
    public static class Impression {

        /** 收藏画像每次必带，最多这么多条 */
        private int favoriteMax = 20;

        /** 未收藏画像每次请求随机携带条数 */
        private int randomCount = 5;

        /** 画像被归档批次印证多少次才生效，默认 3 */
        private int confirmCount = 3;

        /** embedding 余弦相似度达到该值视为同一条画像，默认 0.85 */
        private double embeddingThreshold = 0.85;

        /** 无 embedding 时退回字符 bigram Jaccard，达到该值视为同一条，默认 0.6 */
        private double bigramThreshold = 0.6;

        /** 参与匹配的候选+正式画像最多取最近多少条 */
        private int matchCandidates = 200;
    }
}
