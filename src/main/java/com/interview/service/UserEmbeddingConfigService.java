package com.interview.service;

import com.interview.dto.UserLlmConfigSaveRequest;
import com.interview.llm.EmbeddingConfig;
import com.interview.vo.UserLlmConfigVo;

/**
 * 用户自己的 embedding 配置（可选）。
 * 未配置时不报错：画像匹配退回 trait + bigram，归档照常工作。
 */
public interface UserEmbeddingConfigService {

    /** 按 userId 取配置，供异步归档线程使用；未配置或无法解密返回 null */
    EmbeddingConfig find(Long userId);

    UserLlmConfigVo get(Long userId);

    UserLlmConfigVo save(Long userId, UserLlmConfigSaveRequest request);

    /** 只清空 embedding 三列，不影响 LLM 配置 */
    void clear(Long userId);

    void test(Long userId, UserLlmConfigSaveRequest request);
}
