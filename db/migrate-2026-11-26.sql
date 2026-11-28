-- ------------------------------------------------------------
-- 2026-11-26 增量迁移：记忆归档 + 用户画像 + ngram 检索
-- 用于已有数据的开发库；新建库直接跑 schema.sql 即可
-- 执行：mysql -uroot -p --default-character-set=utf8mb4 < db/migrate-2026-11-26.sql
-- ------------------------------------------------------------

USE interview_assistant;

-- 1. 会话加归档水位
ALTER TABLE `conversation`
    ADD COLUMN `last_archived_message_id` BIGINT UNSIGNED NULL
        COMMENT '归档水位：已归档到的最后一条消息 id' AFTER `last_message_time`;

-- 2. 人格配置删除 tone_mode（2026-11-26 设计决定）
ALTER TABLE `user_ai_profile` DROP COLUMN `tone_mode`;

-- 3. 知识片段加 ngram 全文索引
ALTER TABLE `user_knowledge`
    ADD FULLTEXT KEY `ft_title_summary` (`title`, `summary`) WITH PARSER ngram;

-- 4. 会话归档批次
CREATE TABLE IF NOT EXISTS `conversation_archive` (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id         BIGINT UNSIGNED NOT NULL,
    conversation_id BIGINT UNSIGNED NOT NULL             COMMENT '来源会话，仅溯源，不建外键',
    from_message_id BIGINT UNSIGNED NOT NULL             COMMENT '本次归档的起始消息 id（水位之后第一条）',
    to_message_id   BIGINT UNSIGNED NOT NULL             COMMENT '本次归档覆盖到的最后一条消息 id',
    item_count      INT             NOT NULL DEFAULT 0   COMMENT '写入 user_memory 的条目数',
    status          TINYINT         NOT NULL DEFAULT 0   COMMENT '0处理中 1成功 2失败',
    error_msg       VARCHAR(500)    NOT NULL DEFAULT '',
    llm_call_id     BIGINT UNSIGNED NULL,
    create_time     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_conversation (conversation_id, to_message_id),
    KEY idx_user_create (user_id, create_time),
    KEY idx_status_create (status, create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='会话归档批次';

-- 5. 用户长期记忆条目
CREATE TABLE IF NOT EXISTS `user_memory` (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id         BIGINT UNSIGNED NOT NULL,
    conversation_id BIGINT UNSIGNED NOT NULL             COMMENT '来源会话，仅溯源',
    archive_id      BIGINT UNSIGNED NOT NULL             COMMENT '所属归档批次',
    category        VARCHAR(16)     NOT NULL             COMMENT 'STUDY / PERSONAL / CHAT',
    content         VARCHAR(1000)   NOT NULL             COMMENT '一条可独立检索的记忆',
    keywords        JSON            NULL                 COMMENT '关键词数组',
    create_time     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_user_category (user_id, category, create_time),
    KEY idx_archive (archive_id),
    FULLTEXT KEY ft_content (content) WITH PARSER ngram
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='用户长期记忆条目';

-- 6. AI 对用户的画像判断
CREATE TABLE IF NOT EXISTS `user_impression` (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id     BIGINT UNSIGNED NOT NULL,
    content     VARCHAR(50)     NOT NULL             COMMENT '一句对用户的判断，AI 推断',
    create_time DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_content (user_id, content),
    KEY idx_user (user_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='AI 对用户的画像判断';
