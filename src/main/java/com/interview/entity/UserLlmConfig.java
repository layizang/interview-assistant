package com.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户自己的 LLM API 配置（一人一份）。
 * api_key_cipher 是 AES-GCM 加密后的密文，明文只在调用时临时解密。
 */
@Data
@TableName("user_llm_config")
public class UserLlmConfig {

    @TableId(type = IdType.INPUT)
    private Long userId;

    /** OpenAI 兼容端点，如 https://api.deepseek.com */
    private String baseUrl;

    /** 加密后的 API Key，不存明文 */
    private String apiKeyCipher;

    /** 模型名，如 deepseek-flash */
    private String model;

    /** 画像 embedding 的 OpenAI 兼容端点；为空表示未配置，匹配退回 bigram */
    private String embeddingBaseUrl;

    /** 加密后的 embedding API Key */
    private String embeddingApiKeyCipher;

    /** embedding 模型名，如 text-embedding-3-small / bge-m3 */
    private String embeddingModel;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
