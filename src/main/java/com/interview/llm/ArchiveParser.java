package com.interview.llm;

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
 * 超长 content / impression 截断；关键词与条数做上限。
 */
public final class ArchiveParser {

    private static final Set<String> CATEGORIES = Set.of(
            UserMemory.CATEGORY_STUDY,
            UserMemory.CATEGORY_PERSONAL,
            UserMemory.CATEGORY_CHAT);

    private static final int MAX_CONTENT = 1000;
    private static final int MAX_KEYWORDS = 5;
    private static final int MAX_IMPRESSION = 50;
    private static final int MAX_ITEMS = 10;
    /** 每次归档最多接受 2 条新判断，防止短对话也堆画像 */
    private static final int MAX_IMPRESSIONS = 2;

    private ArchiveParser() {
    }

    public static ArchiveResult parse(String raw) {
        ArchiveResult result;
        try {
            result = JSONUtil.toBean(raw, ArchiveResult.class);
        } catch (Exception e) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "归档结果不是合法 JSON：" + e.getMessage());
        }
        if (result == null) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "归档结果为空");
        }

        List<ArchiveResult.Item> items = result.getItems() == null
                ? new ArrayList<>() : result.getItems();
        List<ArchiveResult.Item> kept = new ArrayList<>();
        for (ArchiveResult.Item item : items) {
            if (item == null) {
                continue;
            }
            String category = item.getCategory() == null
                    ? "" : item.getCategory().trim().toUpperCase();
            if (!CATEGORIES.contains(category)) {
                throw new BizException(ErrorCode.AI_SERVICE_ERROR, "归档结果包含非法 category：" + category);
            }
            String content = item.getContent() == null ? "" : item.getContent().trim();
            if (content.isEmpty()) {
                continue;
            }
            item.setCategory(category);
            item.setContent(truncate(content, MAX_CONTENT));
            List<String> keywords = item.getKeywords() == null
                    ? new ArrayList<>() : item.getKeywords();
            item.setKeywords(keywords.stream()
                    .filter(k -> k != null && !k.isBlank())
                    .map(String::trim)
                    .limit(MAX_KEYWORDS)
                    .toList());
            kept.add(item);
            if (kept.size() >= MAX_ITEMS) {
                break;
            }
        }
        result.setItems(kept);

        List<String> impressions = result.getImpressions() == null
                ? new ArrayList<>() : result.getImpressions();
        result.setImpressions(impressions.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .map(s -> truncate(s, MAX_IMPRESSION))
                .limit(MAX_IMPRESSIONS)
                .toList());
        return result;
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
