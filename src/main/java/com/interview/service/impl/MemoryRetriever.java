package com.interview.service.impl;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.interview.common.KeywordExtractor;
import com.interview.config.AssistantProperties;
import com.interview.entity.UserImpression;
import com.interview.entity.UserMemory;
import com.interview.llm.EmbeddingClient;
import com.interview.llm.EmbeddingConfig;
import com.interview.mapper.UserImpressionMapper;
import com.interview.mapper.UserMemoryMapper;
import com.interview.service.UserEmbeddingConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 聊天上下文里的「画像 + 长期记忆」检索。
 *
 * - 画像：收藏的必带（按收藏时间倒序，最多 favorite-max 条）+ 未收藏的每次随机 random-count 条
 * - 记忆：用户配了 embedding 就走向量（按余弦取 top-k），没配或调用失败退回
 *   ngram 全文 + 英文关键词 LIKE；两种路径最后都按类别配额裁剪：
 *   STUDY 3 / PERSONAL 1 / CHAT 1（出现近况类词时 CHAT 提到 2）
 *
 * 零命中返回空列表，不塞最近几条无关内容。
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
    private static final int MAX_EMBED_LENGTH = 500;

    /** 出现这些词说明用户在聊近况/情绪，CHAT 记忆多带一条 */
    private static final List<String> RECENT_WORDS = List.of(
            "上次", "之前", "最近", "近况", "心情", "状态", "感觉", "现在", "这段时间", "这几天");

    private final UserImpressionMapper userImpressionMapper;
    private final UserMemoryMapper userMemoryMapper;
    private final AssistantProperties assistantProperties;
    private final UserEmbeddingConfigService userEmbeddingConfigService;
    private final EmbeddingClient embeddingClient;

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

        EmbeddingConfig config = userEmbeddingConfigService.find(userId);
        if (embeddingClient.available(config)) {
            try {
                return vectorSearch(userId, q, config);
            } catch (Exception e) {
                log.warn("记忆向量检索失败，退回关键词检索：{}", e.getMessage());
            }
        }
        return keywordSearch(userId, q);
    }

    /** 向量路径：扫描最近 N 条，缺向量的惰性补算并回写，再按余弦取 top-k */
    private List<UserMemory> vectorSearch(Long userId, String query, EmbeddingConfig config) {
        int scanLimit = Math.max(1, assistantProperties.getMemory().getScanLimit());
        List<UserMemory> rows = userMemoryMapper.selectList(new LambdaQueryWrapper<UserMemory>()
                .eq(UserMemory::getUserId, userId)
                .orderByDesc(UserMemory::getId)
                .last("LIMIT " + scanLimit));
        if (rows.isEmpty()) {
            return List.of();
        }

        float[][] vectors = new float[rows.size()][];
        List<Integer> missing = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            UserMemory row = rows.get(i);
            float[] stored = sameModel(row, config) ? parseVector(row.getEmbedding()) : null;
            if (stored == null) {
                missing.add(i);
            } else {
                vectors[i] = stored;
            }
        }
        if (!missing.isEmpty()) {
            List<String> texts = missing.stream()
                    .map(i -> truncate(rows.get(i).getContent(), MAX_EMBED_LENGTH))
                    .toList();
            List<float[]> fresh = embeddingClient.embed(config, texts);
            for (int k = 0; k < missing.size(); k++) {
                int index = missing.get(k);
                vectors[index] = fresh.get(k);
                backfill(rows.get(index), fresh.get(k), config.model());
            }
        }

        float[] queryVector = embeddingClient.embedOne(config, query);
        if (queryVector == null) {
            return List.of();
        }

        double minScore = assistantProperties.getMemory().getMinScore();
        Map<Long, Double> scores = new HashMap<>();
        List<UserMemory> scored = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            if (vectors[i] == null) {
                continue;
            }
            double score = ImpressionMatcher.cosine(queryVector, vectors[i]);
            if (score >= minScore) {
                scores.put(rows.get(i).getId(), score);
                scored.add(rows.get(i));
            }
        }
        scored.sort(Comparator.comparingDouble((UserMemory m) -> scores.get(m.getId())).reversed());
        if (scored.size() > MEMORY_CANDIDATES) {
            scored = scored.subList(0, MEMORY_CANDIDATES);
        }
        return pickByQuota(scored, query);
    }

    /** 关键词路径：ngram 全文 + 英文技术词 LIKE，保持原有行为 */
    private List<UserMemory> keywordSearch(Long userId, String q) {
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
        return pickByQuota(new ArrayList<>(candidates.values()), q);
    }

    private List<UserMemory> pickByQuota(List<UserMemory> candidates, String query) {
        int chatQuota = containsRecentWord(query) ? CHAT_QUOTA_RECENT : CHAT_QUOTA;
        int study = 0;
        int personal = 0;
        int chat = 0;
        List<UserMemory> picked = new ArrayList<>();
        for (UserMemory memory : candidates) {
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

    private boolean sameModel(UserMemory row, EmbeddingConfig config) {
        if (row.getEmbedding() == null || row.getEmbedding().isBlank()) {
            return false;
        }
        return config.model().equals(row.getEmbeddingModel());
    }

    private float[] parseVector(String json) {
        try {
            JSONArray array = JSONUtil.parseArray(json);
            if (array.isEmpty()) {
                return null;
            }
            float[] vector = new float[array.size()];
            for (int i = 0; i < array.size(); i++) {
                vector[i] = array.getFloat(i);
            }
            return vector;
        } catch (Exception e) {
            return null;
        }
    }

    /** 补算的向量回写；失败只记日志，不影响本次检索 */
    private void backfill(UserMemory row, float[] vector, String model) {
        try {
            userMemoryMapper.update(null, new LambdaUpdateWrapper<UserMemory>()
                    .eq(UserMemory::getId, row.getId())
                    .set(UserMemory::getEmbedding, JSONUtil.toJsonStr(vector))
                    .set(UserMemory::getEmbeddingModel, model)
                    .set(UserMemory::getEmbeddingDim, vector.length));
        } catch (Exception e) {
            log.warn("记忆向量回写失败 id={}：{}", row.getId(), e.getMessage());
        }
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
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
