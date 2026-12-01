package com.interview.llm;

import lombok.Data;

import java.util.List;

/**
 * 归档模型的输出结构（assistant-design 6.3）。
 * 不定义工具调用：一次调用返回整个 JSON，整体校验、失败可重试。
 *
 * v3 起 impressions 是对象数组：trait 用于跨批次匹配，content 是给人看的一句话。
 */
@Data
public class ArchiveResult {

    private List<Item> items;

    private List<Impression> impressions;

    @Data
    public static class Item {

        /** STUDY / PERSONAL / CHAT */
        private String category;

        /** 一条可独立检索的记忆，≤1000 字 */
        private String content;

        /** 关键词 */
        private List<String> keywords;
    }

    @Data
    public static class Impression {

        /** 特征标签，≤20 字；同一特征要求模型复用同一个 trait */
        private String trait;

        /** 一句判断，≤50 字 */
        private String content;
    }
}
