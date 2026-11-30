package com.interview.llm;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.config.LlmProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.client.ClientHttpRequestFactories;
import org.springframework.boot.web.client.ClientHttpRequestFactorySettings;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * OpenAI 兼容协议的 LLM 客户端。接口契约见 docs/eval-contract.md。
 *
 * 连接信息（baseUrl / apiKey / model）由每次调用传入，来自当前用户在设置页保存的配置；
 * 类本身无状态，可以安全地被多个用户并发使用。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LlmClient {

    /** 网络错误 / 5xx 最多尝试 2 次（首次 + 重试 1 次） */
    private static final int MAX_ATTEMPTS = 2;

    private final LlmProperties props;

    /**
     * 非流式调用。
     *
     * 流程：组装 body → POST /chat/completions → 解析 choices[0].message.content 和 usage。
     * 4xx 直接失败不重试（key 错、模型不存在，重试也没用）；网络错误 / 5xx 重试 1 次。
     */
    public LlmResponse complete(LlmConfig config, String systemPrompt, String userPrompt) {
        Map<String, Object> body = buildBody(config, systemPrompt, userPrompt, false);
        String requestJson = JSONUtil.toJsonStr(body);
        RestClient client = client(config);

        RuntimeException lastError = null;
        long start = System.currentTimeMillis();
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                // 响应先当字符串收，再自己解析：要同时拿 content 和 usage
                String raw = client.post()
                        .uri("/chat/completions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(String.class);
                return parse(raw, requestJson, System.currentTimeMillis() - start);
            } catch (RestClientResponseException e) {
                int status = e.getStatusCode().value();
                if (!e.getStatusCode().is5xxServerError()) {
                    // 4xx：配置或请求有问题，重试没有意义
                    throw new BizException(ErrorCode.AI_SERVICE_ERROR,
                            "LLM 调用失败 HTTP " + status + "：" + truncate(e.getResponseBodyAsString(), 200));
                }
                lastError = e;
                log.warn("LLM 5xx，第 {}/{} 次尝试失败 status={}", attempt, MAX_ATTEMPTS, status);
            } catch (ResourceAccessException e) {
                // 超时 / 连不上
                lastError = e;
                log.warn("LLM 网络异常，第 {}/{} 次尝试失败：{}", attempt, MAX_ATTEMPTS, e.getMessage());
            }
        }
        throw new BizException(ErrorCode.AI_SERVICE_ERROR,
                "LLM 调用失败：" + (lastError == null ? "未知错误" : lastError.getMessage()));
    }

    /**
     * 流式调用。请求体同 complete()，加 stream=true 和 stream_options.include_usage=true。
     *
     * 用 exchange 拿原始响应流，按行读 SSE 的 data:，把 choices[0].delta.content 回调出去，
     * 同时拼出完整文本。最后一个带 usage 的 chunk 用于统计 token。
     *
     * 不做重试：流已经吐出一部分再重试会造成内容重复；失败由上层记 FAILED，用户可走 4.8。
     */
    public LlmResponse stream(LlmConfig config, String systemPrompt, String userPrompt,
                              Consumer<String> onDelta) {
        return doStream(config, buildBody(config, systemPrompt, userPrompt, true), onDelta);
    }

    /**
     * 聊天流式调用：messages 由上层拼好（system + 历史 + 当前用户消息），
     * 不带 response_format（要自然语言而不是 JSON），temperature 稍高。
     */
    public LlmResponse streamChat(LlmConfig config, List<Map<String, String>> messages,
                                  Consumer<String> onDelta) {
        return doStream(config, buildChatBody(config, messages), onDelta);
    }

    /**
     * 设置页「测试连接」：发一次最小请求，只验证 baseUrl / key / model 是否可用。
     * 不解析内容，2xx 即成功；4xx/网络错误按 AI_SERVICE_ERROR 抛出，由前端展示。
     */
    public void ping(LlmConfig config) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", config.model());
        body.put("messages", List.of(Map.of("role", "user", "content", "ping")));
        body.put("max_tokens", 8);
        try {
            client(config).post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR,
                    "连接失败 HTTP " + e.getStatusCode().value()
                            + "：" + truncate(e.getResponseBodyAsString(), 200));
        } catch (ResourceAccessException e) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "连接失败：" + e.getMessage());
        }
    }

    private LlmResponse doStream(LlmConfig config, Map<String, Object> body, Consumer<String> onDelta) {
        String requestJson = JSONUtil.toJsonStr(body);
        long start = System.currentTimeMillis();

        StringBuilder content = new StringBuilder();
        int[] tokens = new int[2];

        try {
            client(config).post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.TEXT_EVENT_STREAM)
                    .body(body)
                    .exchange((request, response) -> {
                        if (!response.getStatusCode().is2xxSuccessful()) {
                            String err = response.getBody() == null
                                    ? "" : new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                            throw new BizException(ErrorCode.AI_SERVICE_ERROR,
                                    "LLM 流式调用失败 HTTP " + response.getStatusCode().value()
                                            + "：" + truncate(err, 200));
                        }
                        try (BufferedReader reader = new BufferedReader(
                                new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
                            String line;
                            while ((line = reader.readLine()) != null) {
                                if (!line.startsWith("data:")) {
                                    continue;
                                }
                                String data = line.substring(5).trim();
                                if (data.isEmpty() || "[DONE]".equals(data)) {
                                    continue;
                                }
                                handleStreamChunk(data, content, tokens, onDelta);
                            }
                        }
                        return null;
                    });
        } catch (BizException e) {
            throw e;
        } catch (ResourceAccessException e) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "LLM 流式调用网络异常：" + e.getMessage());
        } catch (RestClientResponseException e) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR,
                    "LLM 流式调用失败 HTTP " + e.getStatusCode().value()
                            + "：" + truncate(e.getResponseBodyAsString(), 200));
        }

        if (content.isEmpty()) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "LLM 流式返回内容为空");
        }
        return new LlmResponse(content.toString(), requestJson, tokens[0], tokens[1],
                System.currentTimeMillis() - start);
    }

    private RestClient client(LlmConfig config) {
        ClientHttpRequestFactorySettings settings = ClientHttpRequestFactorySettings.DEFAULTS
                .withConnectTimeout(props.getConnectTimeout())
                .withReadTimeout(props.getReadTimeout());
        return RestClient.builder()
                .baseUrl(config.baseUrl())
                .requestFactory(ClientHttpRequestFactories.get(settings))
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + config.apiKey())
                .build();
    }

    private void handleStreamChunk(String data, StringBuilder content, int[] tokens,
                                   Consumer<String> onDelta) {
        JSONObject json = JSONUtil.parseObj(data);

        // 最后一条 usage chunk 的 choices 为空，必须先取 usage
        JSONObject usage = json.getJSONObject("usage");
        if (usage != null) {
            tokens[0] = usage.getInt("prompt_tokens", tokens[0]);
            tokens[1] = usage.getInt("completion_tokens", tokens[1]);
        }

        JSONArray choices = json.getJSONArray("choices");
        if (choices == null || choices.isEmpty()) {
            return;
        }
        JSONObject delta = choices.getJSONObject(0).getJSONObject("delta");
        if (delta == null) {
            return;
        }
        String piece = delta.getStr("content");
        if (piece != null && !piece.isEmpty()) {
            content.append(piece);
            onDelta.accept(piece);
        }
    }

    /**
     * 组装 OpenAI 兼容请求体。用 LinkedHashMap 是为了 request_json 落库后字段顺序稳定、方便对比。
     */
    private Map<String, Object> buildBody(LlmConfig config, String systemPrompt, String userPrompt,
                                          boolean stream) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", config.model());
        body.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)));
        body.put("temperature", 0.3);
        body.put("max_tokens", 2000);
        body.put("response_format", Map.of("type", "json_object"));
        if (stream) {
            body.put("stream", true);
            // 流式默认不返回 usage，必须显式要求，否则 token 统计为 0
            body.put("stream_options", Map.of("include_usage", true));
        }
        return body;
    }

    /**
     * 聊天请求体。和评估的区别：不强制 JSON、温度更高、消息列表由上层给。
     * 仍要求 include_usage，保证 llm_call_log 能记 token。
     */
    private Map<String, Object> buildChatBody(LlmConfig config, List<Map<String, String>> messages) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", config.model());
        body.put("messages", messages);
        body.put("temperature", 0.7);
        body.put("max_tokens", 2000);
        body.put("stream", true);
        body.put("stream_options", Map.of("include_usage", true));
        return body;
    }

    /** 解析响应。content 为空说明模型没按契约返回，直接失败，不把空串写进库。 */
    private LlmResponse parse(String raw, String requestJson, long latencyMs) {
        JSONObject json = JSONUtil.parseObj(raw);
        JSONArray choices = json.getJSONArray("choices");
        if (choices == null || choices.isEmpty()) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "LLM 返回缺少 choices：" + truncate(raw, 200));
        }
        String content = choices.getJSONObject(0).getJSONObject("message").getStr("content");
        if (content == null || content.isBlank()) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "LLM 返回内容为空");
        }

        JSONObject usage = json.getJSONObject("usage");
        int promptTokens = usage == null ? 0 : usage.getInt("prompt_tokens", 0);
        int completionTokens = usage == null ? 0 : usage.getInt("completion_tokens", 0);
        return new LlmResponse(content, requestJson, promptTokens, completionTokens, latencyMs);
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
