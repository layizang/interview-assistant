-- 2026-12-01：embedding 配置从前端填写（用户 BYOK）
-- 与 LLM 配置同一张表，前缀区分；三列都为空表示未配置，画像匹配退回 bigram。

USE interview_assistant;

ALTER TABLE user_llm_config
    ADD COLUMN embedding_base_url       VARCHAR(255)  NOT NULL DEFAULT '' COMMENT 'embedding 端点，空表示未配置' AFTER model,
    ADD COLUMN embedding_api_key_cipher VARCHAR(1024) NOT NULL DEFAULT '' COMMENT '加密后的 embedding key' AFTER embedding_base_url,
    ADD COLUMN embedding_model          VARCHAR(100)  NOT NULL DEFAULT '' COMMENT 'embedding 模型名' AFTER embedding_api_key_cipher;
