package com.interview.llm;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.interview.config.EmbeddingProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.client.ClientHttpRequestFactories;
import org.springframework.boot.web.client.ClientHttpRequestFactorySettings;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容的 embedding 客户端（POST /embeddings）。
 *
 * 只做一件事：文本列表 → 向量列表。失败直接抛异常，由调用方决定降级；
 * 不在这里重试——归档是异步任务，失败退回 bigram 比拖慢归档更合适。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EmbeddingClient {

    private static final int MAX_BATCH = 64;

    private final EmbeddingProperties props;

    /** 配置完整才可用；任何一项缺失都视为未启用 */
    public boolean available() {
        return props.isEnabled()
                && !blank(props.getBaseUrl())
                && !blank(props.getApiKey())
                && !blank(props.getModel());
    }

    public String model() {
        return props.getModel();
    }

    public List<float[]> embed(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        if (!available()) {
            throw new IllegalStateException("embedding 未配置");
        }
        int batch = Math.max(1, Math.min(MAX_BATCH, props.getBatchSize()));
        List<float[]> result = new ArrayList<>(texts.size());
        for (int from = 0; from < texts.size(); from += batch) {
            int to = Math.min(texts.size(), from + batch);
            result.addAll(request(texts.subList(from, to)));
        }
        return result;
    }

    public float[] embedOne(String text) {
        List<float[]> list = embed(List.of(text));
        return list.isEmpty() ? null : list.get(0);
    }

    private List<float[]> request(List<String> batch) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", props.getModel());
        body.put("input", batch);

        String raw = client().post()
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
            if (props.getDimension() > 0 && vector.length != props.getDimension()) {
                throw new IllegalStateException("embedding 维度 " + vector.length
                        + " 与配置的 " + props.getDimension() + " 不一致");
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

    private RestClient client() {
        ClientHttpRequestFactorySettings settings = ClientHttpRequestFactorySettings.DEFAULTS
                .withConnectTimeout(props.getConnectTimeout())
                .withReadTimeout(props.getReadTimeout());
        return RestClient.builder()
                .baseUrl(props.getBaseUrl())
                .requestFactory(ClientHttpRequestFactories.get(settings))
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.getApiKey())
                .build();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
