package com.interview.service.impl;

import com.interview.common.KeywordExtractor;
import com.interview.config.AssistantProperties;
import com.interview.entity.UserImpression;
import com.interview.entity.UserMemory;
import com.interview.mapper.UserImpressionMapper;
import com.interview.mapper.UserMemoryMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 聊天上下文里的「画像 + 长期记忆」检索。
 *
 * - 画像：收藏的必带（按收藏时间倒序，最多 favorite-max 条）+ 未收藏的每次随机 random-count 条
 * - 记忆：按当前提问做 ngram 全文检索，一次查候选，再按类别配额裁剪
 *   STUDY 3 / PERSONAL 1 / CHAT 1（出现近况类词时 CHAT 提到 2）
 *
 * 零命中返回空列表，不塞最近几条无关内容。检索失败由调用方降级为空上下文。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MemoryRetriever {

    private static final int STUDY_QUOTA = 3;
    private static final int PERSONAL_QUOTA = 1;
    private static final int CHAT_QUOTA = 1;
    private static final int CHAT_QUOTA_RECENT = 2;

    /** 一次多查一些候选，再按类别配额裁剪，尽量保留相关度更高的条目 */
    private static final int MEMORY_CANDIDATES = 20;
    private static final int MAX_QUERY_LENGTH = 200;

    /** 出现这些词说明用户在聊近况/情绪，CHAT 记忆多带一条 */
    private static final List<String> RECENT_WORDS = List.of(
            "上次", "之前", "最近", "近况", "心情", "状态", "感觉", "现在", "这段时间", "这几天");

    private final UserImpressionMapper userImpressionMapper;
    private final UserMemoryMapper userMemoryMapper;
    private final AssistantProperties assistantProperties;

    public List<UserImpression> impressions(Long userId) {
        int favoriteMax = Math.max(0, assistantProperties.getImpression().getFavoriteMax());
        int randomCount = Math.max(0, assistantProperties.getImpression().getRandomCount());

        Map<Long, UserImpression> merged = new LinkedHashMap<>();
        if (favoriteMax > 0) {
            for (UserImpression item : userImpressionMapper.selectFavorites(userId, favoriteMax)) {
                merged.put(item.getId(), item);
            }
        }
        if (randomCount > 0) {
            for (UserImpression item : userImpressionMapper.selectRandomUnfavorited(userId, randomCount)) {
                merged.putIfAbsent(item.getId(), item);
            }
        }
        return new ArrayList<>(merged.values());
    }

    public List<UserMemory> memories(Long userId, String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        String q = query.strip();
        if (q.length() > MAX_QUERY_LENGTH) {
            q = q.substring(0, MAX_QUERY_LENGTH);
        }

        // 英文技术词（Java/AQS/JVM）不在 ngram 索引里，先按关键词 LIKE 查一轮
        Map<Long, UserMemory> candidates = new LinkedHashMap<>();
        List<String> keywords = KeywordExtractor.extract(q);
        if (!keywords.isEmpty()) {
            for (UserMemory memory : userMemoryMapper.searchByKeywords(userId, keywords, MEMORY_CANDIDATES)) {
                candidates.putIfAbsent(memory.getId(), memory);
            }
        }
        for (UserMemory memory : userMemoryMapper.search(userId, q, MEMORY_CANDIDATES)) {
            candidates.putIfAbsent(memory.getId(), memory);
        }

        int chatQuota = containsRecentWord(q) ? CHAT_QUOTA_RECENT : CHAT_QUOTA;
        int study = 0;
        int personal = 0;
        int chat = 0;
        List<UserMemory> picked = new ArrayList<>();
        for (UserMemory memory : candidates.values()) {
            String category = memory.getCategory();
            if (UserMemory.CATEGORY_STUDY.equals(category) && study < STUDY_QUOTA) {
                picked.add(memory);
                study++;
            } else if (UserMemory.CATEGORY_PERSONAL.equals(category) && personal < PERSONAL_QUOTA) {
                picked.add(memory);
                personal++;
            } else if (UserMemory.CATEGORY_CHAT.equals(category) && chat < chatQuota) {
                picked.add(memory);
                chat++;
            }
        }
        return picked;
    }

    private boolean containsRecentWord(String query) {
        for (String word : RECENT_WORDS) {
            if (query.contains(word)) {
                return true;
            }
        }
        return false;
    }
}
