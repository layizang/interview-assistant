package com.interview.service.impl;

import com.interview.common.ApiKeyCipher;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.dto.UserLlmConfigSaveRequest;
import com.interview.entity.UserLlmConfig;
import com.interview.llm.LlmClient;
import com.interview.llm.LlmConfig;
import com.interview.mapper.UserLlmConfigMapper;
import com.interview.service.UserLlmConfigService;
import com.interview.vo.UserLlmConfigVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 用户 LLM 配置的读写。key 只以密文落库，出库时在内存里解密；
 * 日志与接口回显都不出现明文。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserLlmConfigServiceImpl implements UserLlmConfigService {

    private static final int MAX_BASE_URL = 255;
    private static final int MAX_MODEL = 100;
    private static final int MAX_API_KEY = 512;

    private final UserLlmConfigMapper mapper;
    private final ApiKeyCipher cipher;
    private final LlmClient llmClient;

    @Override
    public LlmConfig require(Long userId) {
        UserLlmConfig row = mapper.selectById(userId);
        if (row == null || isBlank(row.getApiKeyCipher())) {
            throw new BizException(ErrorCode.PARAM_ERROR,
                    "尚未配置 LLM API：请到「AI 设置」填写 Base URL、API Key 和模型");
        }
        String apiKey;
        try {
            apiKey = cipher.decrypt(row.getApiKeyCipher());
        } catch (IllegalStateException e) {
            throw new BizException(ErrorCode.PARAM_ERROR,
                    "API Key 无法解密（加密密钥可能已更换），请重新填写");
        }
        if (isBlank(row.getBaseUrl()) || isBlank(row.getModel()) || isBlank(apiKey)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "LLM 配置不完整，请重新填写");
        }
        return new LlmConfig(row.getBaseUrl(), apiKey, row.getModel());
    }

    @Override
    public UserLlmConfigVo get(Long userId) {
        UserLlmConfig row = mapper.selectById(userId);
        if (row == null || isBlank(row.getApiKeyCipher())) {
            return new UserLlmConfigVo(false, "", "", "");
        }
        String masked;
        try {
            masked = mask(cipher.decrypt(row.getApiKeyCipher()));
        } catch (IllegalStateException e) {
            masked = "****（无法解密，请重新填写）";
        }
        return new UserLlmConfigVo(true, row.getBaseUrl(), row.getModel(), masked);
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
        // 防止账号 token 泄露后把旧 Key 转发到攻击者控制的地址
        if (isBlank(apiKey) && row != null && !baseUrl.equals(row.getBaseUrl())) {
            throw new BizException(ErrorCode.PARAM_ERROR,
                    "更换 Base URL 时必须重新填写 API Key");
        }
        String keyCipher;
        if (isBlank(apiKey)) {
            if (row == null || isBlank(row.getApiKeyCipher())) {
                throw new BizException(ErrorCode.PARAM_ERROR, "首次配置必须填写 API Key");
            }
            keyCipher = row.getApiKeyCipher();
        } else {
            if (apiKey.length() > MAX_API_KEY) {
                throw new BizException(ErrorCode.PARAM_ERROR, "API Key 过长");
            }
            keyCipher = cipher.encrypt(apiKey);
        }

        LocalDateTime now = LocalDateTime.now();
        UserLlmConfig entity = new UserLlmConfig();
        entity.setUserId(userId);
        entity.setBaseUrl(baseUrl);
        entity.setApiKeyCipher(keyCipher);
        entity.setModel(model);
        entity.setUpdateTime(now);
        if (row == null) {
            entity.setCreateTime(now);
            mapper.insert(entity);
        } else {
            mapper.updateById(entity);
        }
        log.info("用户{}更新了 LLM 配置 baseUrl={} model={}", userId, baseUrl, model);
        return get(userId);
    }

    @Override
    public void clear(Long userId) {
        mapper.deleteById(userId);
        log.info("用户{}清空了 LLM 配置", userId);
    }

    @Override
    public void test(Long userId, UserLlmConfigSaveRequest request) {
        UserLlmConfig row = mapper.selectById(userId);
        String requestedBase = request == null ? "" : trim(request.getBaseUrl());
        String requestedModel = request == null ? "" : trim(request.getModel());
        String requestedKey = request == null ? "" : trim(request.getApiKey());

        String baseUrl = normalizeBaseUrl(!isBlank(requestedBase)
                ? requestedBase : (row == null ? "" : row.getBaseUrl()));
        String model = normalizeModel(!isBlank(requestedModel)
                ? requestedModel : (row == null ? "" : row.getModel()));

        String apiKey;
        if (!isBlank(requestedKey)) {
            apiKey = requestedKey;
        } else {
            if (row == null || isBlank(row.getApiKeyCipher())) {
                throw new BizException(ErrorCode.PARAM_ERROR, "请先填写 API Key");
            }
            // 换地址测试也必须重填 Key，避免用旧 Key 探测任意地址
            if (!baseUrl.equals(row.getBaseUrl())) {
                throw new BizException(ErrorCode.PARAM_ERROR,
                        "更换 Base URL 时必须重新填写 API Key");
            }
            try {
                apiKey = cipher.decrypt(row.getApiKeyCipher());
            } catch (IllegalStateException e) {
                throw new BizException(ErrorCode.PARAM_ERROR, "API Key 无法解密，请重新填写");
            }
        }
        llmClient.ping(new LlmConfig(baseUrl, apiKey, model));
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
