package com.interview.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.interview.common.ApiKeyCipher;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.dto.UserLlmConfigSaveRequest;
import com.interview.entity.UserLlmConfig;
import com.interview.llm.EmbeddingClient;
import com.interview.llm.EmbeddingConfig;
import com.interview.mapper.UserLlmConfigMapper;
import com.interview.service.UserEmbeddingConfigService;
import com.interview.vo.UserLlmConfigVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 用户 embedding 配置，存在 user_llm_config 的 embedding_* 列。
 * 与 LLM 配置同一套加密和「换地址必须重填 Key」规则。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserEmbeddingConfigServiceImpl implements UserEmbeddingConfigService {

    private static final int MAX_BASE_URL = 255;
    private static final int MAX_MODEL = 100;
    private static final int MAX_API_KEY = 512;

    private final UserLlmConfigMapper mapper;
    private final ApiKeyCipher cipher;
    private final EmbeddingClient embeddingClient;

    @Override
    public EmbeddingConfig find(Long userId) {
        UserLlmConfig row = mapper.selectById(userId);
        if (row == null || isBlank(row.getEmbeddingApiKeyCipher())
                || isBlank(row.getEmbeddingBaseUrl()) || isBlank(row.getEmbeddingModel())) {
            return null;
        }
        try {
            return new EmbeddingConfig(row.getEmbeddingBaseUrl(),
                    cipher.decrypt(row.getEmbeddingApiKeyCipher()), row.getEmbeddingModel());
        } catch (IllegalStateException e) {
            log.warn("用户{}的 embedding key 无法解密，退回 bigram", userId);
            return null;
        }
    }

    @Override
    public UserLlmConfigVo get(Long userId) {
        UserLlmConfig row = mapper.selectById(userId);
        if (row == null || isBlank(row.getEmbeddingApiKeyCipher())) {
            return new UserLlmConfigVo(false, "", "", "");
        }
        String masked;
        try {
            masked = mask(cipher.decrypt(row.getEmbeddingApiKeyCipher()));
        } catch (IllegalStateException e) {
            masked = "****（无法解密，请重新填写）";
        }
        return new UserLlmConfigVo(true, row.getEmbeddingBaseUrl(), row.getEmbeddingModel(), masked);
    }

    @Override
    public UserLlmConfigVo save(Long userId, UserLlmConfigSaveRequest request) {
        if (request == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请求体不能为空");
        }
        String baseUrl = normalizeBaseUrl(request.getBaseUrl());
        String model = normalizeModel(request.getModel());
        String apiKey = trim(request.getApiKey());

        UserLlmConfig row = mapper.selectById(userId);
        // 与 LLM 配置同一防护：换地址必须重填 Key，避免旧 Key 被转发
        if (isBlank(apiKey) && row != null && !baseUrl.equals(row.getEmbeddingBaseUrl())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "更换 Base URL 时必须重新填写 API Key");
        }
        String keyCipher;
        if (isBlank(apiKey)) {
            if (row == null || isBlank(row.getEmbeddingApiKeyCipher())) {
                throw new BizException(ErrorCode.PARAM_ERROR, "首次配置必须填写 API Key");
            }
            keyCipher = row.getEmbeddingApiKeyCipher();
        } else {
            if (apiKey.length() > MAX_API_KEY) {
                throw new BizException(ErrorCode.PARAM_ERROR, "API Key 过长");
            }
            keyCipher = cipher.encrypt(apiKey);
        }

        if (row == null) {
            UserLlmConfig entity = new UserLlmConfig();
            entity.setUserId(userId);
            entity.setBaseUrl("");
            entity.setApiKeyCipher("");
            entity.setModel("");
            entity.setEmbeddingBaseUrl(baseUrl);
            entity.setEmbeddingApiKeyCipher(keyCipher);
            entity.setEmbeddingModel(model);
            entity.setCreateTime(LocalDateTime.now());
            entity.setUpdateTime(LocalDateTime.now());
            mapper.insert(entity);
        } else {
            mapper.update(null, new LambdaUpdateWrapper<UserLlmConfig>()
                    .eq(UserLlmConfig::getUserId, userId)
                    .set(UserLlmConfig::getEmbeddingBaseUrl, baseUrl)
                    .set(UserLlmConfig::getEmbeddingApiKeyCipher, keyCipher)
                    .set(UserLlmConfig::getEmbeddingModel, model));
        }
        log.info("用户{}更新了 embedding 配置 baseUrl={} model={}", userId, baseUrl, model);
        return get(userId);
    }

    @Override
    public void clear(Long userId) {
        mapper.update(null, new LambdaUpdateWrapper<UserLlmConfig>()
                .eq(UserLlmConfig::getUserId, userId)
                .set(UserLlmConfig::getEmbeddingBaseUrl, "")
                .set(UserLlmConfig::getEmbeddingApiKeyCipher, "")
                .set(UserLlmConfig::getEmbeddingModel, ""));
        log.info("用户{}清空了 embedding 配置", userId);
    }

    @Override
    public void test(Long userId, UserLlmConfigSaveRequest request) {
        UserLlmConfig row = mapper.selectById(userId);
        String requestedBase = request == null ? "" : trim(request.getBaseUrl());
        String requestedModel = request == null ? "" : trim(request.getModel());
        String requestedKey = request == null ? "" : trim(request.getApiKey());

        String baseUrl = normalizeBaseUrl(!isBlank(requestedBase)
                ? requestedBase : (row == null ? "" : row.getEmbeddingBaseUrl()));
        String model = normalizeModel(!isBlank(requestedModel)
                ? requestedModel : (row == null ? "" : row.getEmbeddingModel()));

        String apiKey;
        if (!isBlank(requestedKey)) {
            apiKey = requestedKey;
        } else {
            if (row == null || isBlank(row.getEmbeddingApiKeyCipher())) {
                throw new BizException(ErrorCode.PARAM_ERROR, "请先填写 API Key");
            }
            if (!baseUrl.equals(row.getEmbeddingBaseUrl())) {
                throw new BizException(ErrorCode.PARAM_ERROR,
                        "更换 Base URL 时必须重新填写 API Key");
            }
            try {
                apiKey = cipher.decrypt(row.getEmbeddingApiKeyCipher());
            } catch (IllegalStateException e) {
                throw new BizException(ErrorCode.PARAM_ERROR, "API Key 无法解密，请重新填写");
            }
        }
        float[] vector = embeddingClient.embedOne(new EmbeddingConfig(baseUrl, apiKey, model), "测试");
        if (vector == null || vector.length == 0) {
            throw new BizException(ErrorCode.AI_SERVICE_ERROR, "embedding 返回空向量");
        }
        log.info("用户{} embeddings 测试成功 dimension={}", userId, vector.length);
    }

    private String normalizeBaseUrl(String raw) {
        String baseUrl = trim(raw);
        if (isBlank(baseUrl)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "Base URL 不能为空");
        }
        if (baseUrl.length() > MAX_BASE_URL) {
            throw new BizException(ErrorCode.PARAM_ERROR, "Base URL 过长");
        }
        if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
            throw new BizException(ErrorCode.PARAM_ERROR, "Base URL 必须以 http:// 或 https:// 开头");
        }
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl;
    }

    private String normalizeModel(String raw) {
        String model = trim(raw);
        if (isBlank(model)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "模型名不能为空");
        }
        if (model.length() > MAX_MODEL) {
            throw new BizException(ErrorCode.PARAM_ERROR, "模型名过长");
        }
        return model;
    }

    private String mask(String apiKey) {
        if (apiKey.length() <= 8) {
            return "****";
        }
        return apiKey.substring(0, 3) + "****" + apiKey.substring(apiKey.length() - 4);
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
