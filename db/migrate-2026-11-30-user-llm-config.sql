-- 2026-11-30：每个用户自己的 LLM API 配置（BYOK）
-- 对已有开发库执行；schema.sql 已包含同一段，新建库直接跑 schema 即可。
USE interview_assistant;

CREATE TABLE IF NOT EXISTS `user_llm_config` (
    user_id        BIGINT UNSIGNED NOT NULL,
    base_url       VARCHAR(255)    NOT NULL DEFAULT '' COMMENT 'OpenAI 兼容端点，如 https://api.deepseek.com',
    api_key_cipher VARCHAR(1024)   NOT NULL DEFAULT '' COMMENT 'AES-GCM 加密后的 key，不存明文',
    model          VARCHAR(100)    NOT NULL DEFAULT '' COMMENT '模型名，如 deepseek-flash',
    create_time    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='用户 LLM API 配置';
