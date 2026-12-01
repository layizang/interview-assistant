package com.interview.service.impl;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.interview.config.AssistantProperties;
import com.interview.entity.UserImpression;
import com.interview.llm.ArchiveResult;
import com.interview.llm.EmbeddingClient;
import com.interview.llm.EmbeddingConfig;
import com.interview.mapper.UserImpressionMapper;
import com.interview.service.UserEmbeddingConfigService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 画像 v3 匹配：把一次归档里模型给出的 {trait, content} 归并到已有画像上。
 *
 * 顺序（混合三层）：
 * 1. trait 归一化后精确相等；
 * 2. embedding 余弦相似度 ≥ 阈值；
 * 3. embedding 不可用时，字符 bigram Jaccard ≥ 阈值。
 * 都没命中就是新候选。
 *
 * 这批只做匹配，不写库；embedding 的网络调用全部发生在事务外，
 * 结果交给 ArchivePersister 在一个短事务里累加/晋升/插入。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ImpressionMatcher {

    private static final String LEGACY_PREFIX = "legacy-";

    private final UserImpressionMapper userImpressionMapper;
    private final EmbeddingClient embeddingClient;
    private final UserEmbeddingConfigService userEmbeddingConfigService;
    private final AssistantProperties assistantProperties;

    @Data
    public static class Decision {

        private String trait;

        private String content;

        /** 命中的已有画像 id；null 表示新建候选 */
        private Long matchedId;

        /** 命中方式：trait / embedding / bigram / new，仅用于日志 */
        private String matchedBy;

        private double score;

        /** 本次算出的向量；新建时落库，命中但旧行没有向量时惰性补算 */
        private float[] embedding;

        private String embeddingModel;

        private int embeddingDim;
    }

    public List<Decision> match(Long userId, List<ArchiveResult.Impression> incoming) {
        if (incoming == null || incoming.isEmpty()) {
            return List.of();
        }
        AssistantProperties.Impression conf = assistantProperties.getImpression();
        int limit = Math.max(1, conf.getMatchCandidates());
        List<UserImpression> rows = userImpressionMapper.selectList(new LambdaQueryWrapper<UserImpression>()
                .eq(UserImpression::getUserId, userId)
                .orderByDesc(UserImpression::getLastSeenTime)
                .orderByDesc(UserImpression::getId)
                .last("LIMIT " + limit));

        Map<String, UserImpression> byTrait = new HashMap<>();
        for (UserImpression row : rows) {
            String key = normalize(row.getTrait());
            if (!key.isEmpty()) {
                byTrait.putIfAbsent(key, row);
            }
        }

        EmbeddingConfig embeddingConfig = userEmbeddingConfigService.find(userId);
        boolean useEmbedding = embeddingClient.available(embeddingConfig);
        float[][] rowVectors = new float[rows.size()][];
        float[][] incomingVectors = new float[incoming.size()][];

        if (useEmbedding) {
            try {
                // 已存且模型一致的向量直接用；缺失或换过模型的只补算这些行
                List<Integer> missing = new ArrayList<>();
                for (int i = 0; i < rows.size(); i++) {
                    float[] stored = sameModel(rows.get(i), embeddingConfig)
                            ? parseVector(rows.get(i).getEmbedding()) : null;
                    if (stored == null) {
                        missing.add(i);
                    } else {
                        rowVectors[i] = stored;
                    }
                }
                if (!missing.isEmpty()) {
                    List<String> texts = missing.stream()
                            .map(i -> embedText(rows.get(i)))
                            .toList();
                    List<float[]> vectors = embeddingClient.embed(embeddingConfig, texts);
                    for (int k = 0; k < missing.size(); k++) {
                        rowVectors[missing.get(k)] = vectors.get(k);
                    }
                }
                List<String> incomingTexts = incoming.stream()
                        .map(p -> embedText(p.getTrait(), p.getContent()))
                        .toList();
                List<float[]> vectors = embeddingClient.embed(embeddingConfig, incomingTexts);
                for (int i = 0; i < incoming.size(); i++) {
                    incomingVectors[i] = vectors.get(i);
                }
            } catch (Exception e) {
                log.warn("embedding 匹配失败，退回 bigram：{}", e.getMessage());
                useEmbedding = false;
            }
        }

        List<Decision> decisions = new ArrayList<>();
        Set<String> seenTraits = new HashSet<>();
        Set<Long> matchedIds = new HashSet<>();
        Map<String, Decision> newByTrait = new HashMap<>();

        for (int i = 0; i < incoming.size(); i++) {
            ArchiveResult.Impression impression = incoming.get(i);
            String traitKey = normalize(impression.getTrait());
            if (traitKey.isEmpty() || !seenTraits.add(traitKey)) {
                continue;
            }

            Decision decision = new Decision();
            decision.setTrait(impression.getTrait());
            decision.setContent(impression.getContent());
            if (useEmbedding && incomingVectors[i] != null) {
                decision.setEmbedding(incomingVectors[i]);
                decision.setEmbeddingModel(embeddingConfig.model());
                decision.setEmbeddingDim(incomingVectors[i].length);
            }

            // 1. trait 精确
            UserImpression sameTrait = byTrait.get(traitKey);
            if (sameTrait != null) {
                decision.setMatchedId(sameTrait.getId());
                decision.setMatchedBy("trait");
                decision.setScore(1.0);
                decisions.add(decision);
                matchedIds.add(sameTrait.getId());
                continue;
            }

            // 2. embedding 余弦
            if (useEmbedding) {
                int best = bestIndex(decision.getEmbedding(), rowVectors);
                if (best >= 0) {
                    double score = cosine(decision.getEmbedding(), rowVectors[best]);
                    if (score >= conf.getEmbeddingThreshold()) {
                        Long id = rows.get(best).getId();
                        // 一批内一个 trait 只计一次：同一条画像被两个 trait 命中时只算一次
                        if (matchedIds.add(id)) {
                            decision.setMatchedId(id);
                            decision.setMatchedBy("embedding");
                            decision.setScore(score);
                            decisions.add(decision);
                        }
                        continue;
                    }
                }
            }

            // 3. 字符 bigram 兜底（embedding 关闭/失败时也会走到这里）
            int bestBigram = bestBigramIndex(impression, rows);
            if (bestBigram >= 0) {
                double score = bigramJaccard(embedText(impression.getTrait(), impression.getContent()),
                        embedText(rows.get(bestBigram)));
                if (score >= conf.getBigramThreshold()) {
                    Long id = rows.get(bestBigram).getId();
                    if (matchedIds.add(id)) {
                        decision.setMatchedId(id);
                        decision.setMatchedBy("bigram");
                        decision.setScore(score);
                        decisions.add(decision);
                    }
                    continue;
                }
            }

            // 4. 新建；同一批里同 trait 只保留第一条
            Decision existingNew = newByTrait.get(traitKey);
            if (existingNew == null) {
                decision.setMatchedBy("new");
                newByTrait.put(traitKey, decision);
                decisions.add(decision);
            }
        }
        return decisions;
    }

    /**
     * 匹配文本：正常用「trait：content」；legacy 画像的 trait 是 legacy-id，
     * 带进去只会稀释相似度，所以只比 content。
     */
    static String embedText(String trait, String content) {
        String c = content == null ? "" : content.strip();
        String t = trait == null ? "" : trait.strip();
        if (t.isEmpty() || t.startsWith(LEGACY_PREFIX)) {
            return c;
        }
        return t + "：" + c;
    }

    private String embedText(UserImpression row) {
        return embedText(row.getTrait(), row.getContent());
    }

    private int bestIndex(float[] vector, float[][] vectors) {
        if (vector == null) {
            return -1;
        }
        int best = -1;
        double bestScore = -1;
        for (int i = 0; i < vectors.length; i++) {
            if (vectors[i] == null) {
                continue;
            }
            double score = cosine(vector, vectors[i]);
            if (score > bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    private int bestBigramIndex(ArchiveResult.Impression impression, List<UserImpression> rows) {
        String text = embedText(impression.getTrait(), impression.getContent());
        int best = -1;
        double bestScore = -1;
        for (int i = 0; i < rows.size(); i++) {
            double score = bigramJaccard(text, embedText(rows.get(i)));
            if (score > bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    private boolean sameModel(UserImpression row, EmbeddingConfig config) {
        if (row.getEmbedding() == null || row.getEmbedding().isBlank()) {
            return false;
        }
        String model = row.getEmbeddingModel();
        return model != null && model.equals(config.model());
    }

    /** 库里存的是 JSON 数组；解析失败按「没有向量」处理，本次重算 */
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

    /** 去空白、标点、符号并转小写；用于 trait 精确匹配 */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{P}\\p{S}]", "");
    }

    /** 字符 bigram 的 Jaccard 相似度，embedding 不可用时的兜底 */
    public static double bigramJaccard(String a, String b) {
        Set<String> sa = bigrams(a);
        Set<String> sb = bigrams(b);
        if (sa.isEmpty() || sb.isEmpty()) {
            return 0;
        }
        Set<String> inter = new HashSet<>(sa);
        inter.retainAll(sb);
        Set<String> union = new HashSet<>(sa);
        union.addAll(sb);
        return (double) inter.size() / union.size();
    }

    private static Set<String> bigrams(String text) {
        String s = normalize(text);
        Set<String> set = new HashSet<>();
        if (s.length() == 1) {
            set.add(s);
            return set;
        }
        for (int i = 0; i + 1 < s.length(); i++) {
            set.add(s.substring(i, i + 2));
        }
        return set;
    }

    public static double cosine(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length || a.length == 0) {
            return 0;
        }
        double dot = 0;
        double na = 0;
        double nb = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        if (na == 0 || nb == 0) {
            return 0;
        }
        return dot / (Math.sqrt(na) * Math.sqrt(nb));
    }
}
