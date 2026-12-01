package com.interview.llm;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.client.ClientHttpRequestFactories;
import org.springframework.boot.web.client.ClientHttpRequestFactorySettings;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容的 embedding 客户端（POST /embeddings）。
 *
 * 连接信息由每次调用传入（用户设置页保存），类本身无状态。
 * 只做一件事：文本列表 → 向量列表。失败直接抛异常，由调用方退回 bigram。
 */
@Slf4j
@Component
public class EmbeddingClient {

    /** 兼容 bge 类服务常见的单批上限 */
    private static final int MAX_BATCH = 32;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(30);

    /** 三项都填了才可用 */
    public boolean available(EmbeddingConfig config) {
        return config != null
                && !blank(config.baseUrl())
                && !blank(config.apiKey())
                && !blank(config.model());
    }

    public List<float[]> embed(EmbeddingConfig config, List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        if (!available(config)) {
            throw new IllegalStateException("embedding 未配置");
        }
        List<float[]> result = new ArrayList<>(texts.size());
        for (int from = 0; from < texts.size(); from += MAX_BATCH) {
            int to = Math.min(texts.size(), from + MAX_BATCH);
            result.addAll(request(config, texts.subList(from, to)));
        }
        return result;
    }

    public float[] embedOne(EmbeddingConfig config, String text) {
        List<float[]> list = embed(config, List.of(text));
        return list.isEmpty() ? null : list.get(0);
    }

    private List<float[]> request(EmbeddingConfig config, List<String> batch) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", config.model());
        body.put("input", batch);

        String raw = client(config).post()
                .uri("/embeddings")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);

        JSONObject json = JSONUtil.parseObj(raw);
        JSONArray data = json.getJSONArray("data");
        if (data == null || data.size() != batch.size()) {
            throw new IllegalStateException("embedding 返回条目数与请求不一致");
        }
        float[][] vectors = new float[batch.size()][];
        for (int i = 0; i < data.size(); i++) {
            JSONObject item = data.getJSONObject(i);
            int index = item.getInt("index", i);
            if (index < 0 || index >= vectors.length) {
                throw new IllegalStateException("embedding 返回的 index 越界：" + index);
            }
            JSONArray values = item.getJSONArray("embedding");
            if (values == null || values.isEmpty()) {
                throw new IllegalStateException("embedding 返回空向量");
            }
            float[] vector = new float[values.size()];
            for (int k = 0; k < values.size(); k++) {
                vector[k] = values.getFloat(k);
            }
            vectors[index] = vector;
        }
        for (float[] v : vectors) {
            if (v == null) {
                throw new IllegalStateException("embedding 返回向量缺失");
            }
        }
        return List.of(vectors);
    }

    private RestClient client(EmbeddingConfig config) {
        ClientHttpRequestFactorySettings settings = ClientHttpRequestFactorySettings.DEFAULTS
                .withConnectTimeout(CONNECT_TIMEOUT)
                .withReadTimeout(READ_TIMEOUT);
        return RestClient.builder()
                .baseUrl(config.baseUrl())
                .requestFactory(ClientHttpRequestFactories.get(settings))
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + config.apiKey())
                .build();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
