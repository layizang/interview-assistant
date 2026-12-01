package com.interview.llm;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.entity.UserMemory;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 归档输出解析 + 契约校验。失败抛 502，调用方把批次标 FAILED，可重试。
 * 容错边界：category 非法直接失败（会影响检索分桶）；
 * 超长 content / trait / impression 截断；缺 trait 或空内容的画像直接丢弃。
 */
public final class ArchiveParser {

    private static final Set<String> CATEGORIES = Set.of(
            UserMemory.CATEGORY_STUDY,
            UserMemory.CATEGORY_PERSONAL,
            UserMemory.CATEGORY_CHAT);

    private static final int MAX_CONTENT = 1000;
    private static final int MAX_KEYWORDS = 5;
    private static final int MAX_IMPRESSION = 50;
    private static final int MAX_TRAIT = 20;
    private static final int MAX_ITEMS = 10;
    /** 每次归档最多接受 2 条画像，防止短对话也堆画像 */
    private static final int MAX_IMPRESSIONS = 2;

    private ArchiveParser() {
    }

    public static ArchiveResult parse(String raw) {
        JSONObject root;
        try {
            root = JSONUtil.parseObj(raw);
        } catch (Exception e) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "归档结果不是合法 JSON：" + e.getMessage());
        }
        if (root == null) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "归档结果为空");
        }

        ArchiveResult result = new ArchiveResult();
        result.setItems(parseItems(root));
        result.setImpressions(parseImpressions(root));
        return result;
    }

    private static List<ArchiveResult.Item> parseItems(JSONObject root) {
        JSONArray array = root.getJSONArray("items");
        List<ArchiveResult.Item> kept = new ArrayList<>();
        if (array == null) {
            return kept;
        }
        for (int i = 0; i < array.size(); i++) {
            JSONObject node;
            try {
                node = array.getJSONObject(i);
            } catch (Exception e) {
                continue;
            }
            if (node == null) {
                continue;
            }
            String category = node.getStr("category") == null
                    ? "" : node.getStr("category").trim().toUpperCase();
            if (!CATEGORIES.contains(category)) {
                throw new BizException(ErrorCode.AI_SERVICE_ERROR, "归档结果包含非法 category：" + category);
            }
            String content = node.getStr("content") == null ? "" : node.getStr("content").trim();
            if (content.isEmpty()) {
                continue;
            }
            ArchiveResult.Item item = new ArchiveResult.Item();
            item.setCategory(category);
            item.setContent(truncate(content, MAX_CONTENT));
            JSONArray keywords = node.getJSONArray("keywords");
            List<String> words = new ArrayList<>();
            if (keywords != null) {
                for (int k = 0; k < keywords.size() && words.size() < MAX_KEYWORDS; k++) {
                    String word = keywords.getStr(k);
                    if (word != null && !word.isBlank()) {
                        words.add(word.trim());
                    }
                }
            }
            item.setKeywords(words);
            kept.add(item);
            if (kept.size() >= MAX_ITEMS) {
                break;
            }
        }
        return kept;
    }

    /**
     * v3 契约：impressions 是 {trait, content} 对象。
     * 只认对象——旧版纯字符串没有 trait，无法参与匹配，直接丢弃。
     */
    private static List<ArchiveResult.Impression> parseImpressions(JSONObject root) {
        JSONArray array = root.getJSONArray("impressions");
        List<ArchiveResult.Impression> kept = new ArrayList<>();
        if (array == null) {
            return kept;
        }
        for (int i = 0; i < array.size() && kept.size() < MAX_IMPRESSIONS; i++) {
            Object element = array.get(i);
            if (!(element instanceof JSONObject node)) {
                continue;
            }
            String trait = node.getStr("trait") == null ? "" : node.getStr("trait").trim();
            String content = node.getStr("content") == null ? "" : node.getStr("content").trim();
            if (trait.isEmpty() || content.isEmpty()) {
                continue;
            }
            ArchiveResult.Impression impression = new ArchiveResult.Impression();
            impression.setTrait(truncate(trait, MAX_TRAIT));
            impression.setContent(truncate(content, MAX_IMPRESSION));
            kept.add(impression);
        }
        return kept;
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
