package com.interview.service;

import com.interview.dto.UserLlmConfigSaveRequest;
import com.interview.llm.LlmConfig;
import com.interview.vo.UserLlmConfigVo;

/**
 * 用户自己的 LLM 配置。AI 调用前统一走 {@link #require(Long)}，
 * 未配置直接 400，不再回退到部署者全局 key。
 */
public interface UserLlmConfigService {

    /** 取当前用户可用的配置；未配置或无法解密时抛 400 */
    LlmConfig require(Long userId);

    UserLlmConfigVo get(Long userId);

    UserLlmConfigVo save(Long userId, UserLlmConfigSaveRequest request);

    void clear(Long userId);

    /** 用已保存的 key 或本次请求里的 key 发一次最小调用，验证连通性 */
    void test(Long userId, UserLlmConfigSaveRequest request);
}
