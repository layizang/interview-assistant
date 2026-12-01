-- 2026-12-01：AI 画像 v3（多次印证才生效）
-- 旧画像按已印证迁移：trait=legacy-<id>、hit_count=3、confirmed=1，向量留空，
-- 下次归档时惰性补算。新建库直接跑 schema.sql 即可，不需要这个脚本。

USE interview_assistant;

ALTER TABLE user_impression
    DROP INDEX uk_user_content,
    ADD COLUMN trait           VARCHAR(32) NULL                 AFTER user_id,
    ADD COLUMN hit_count       INT         NOT NULL DEFAULT 1   AFTER content,
    ADD COLUMN confirmed       TINYINT     NOT NULL DEFAULT 0   AFTER hit_count,
    ADD COLUMN last_seen_time  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) AFTER confirmed,
    ADD COLUMN embedding       JSON        NULL                 AFTER last_seen_time,
    ADD COLUMN embedding_model VARCHAR(64) NULL                 AFTER embedding,
    ADD COLUMN embedding_dim   SMALLINT    NULL                 AFTER embedding_model,
    ADD KEY idx_user_confirmed (user_id, confirmed);

-- 现有画像都是已经生效的判断，直接标记为已印证
UPDATE user_impression
SET trait          = CONCAT('legacy-', id),
    hit_count      = 3,
    confirmed      = 1,
    last_seen_time = COALESCE(create_time, CURRENT_TIMESTAMP(3));

ALTER TABLE user_impression
    MODIFY COLUMN trait VARCHAR(32) NOT NULL,
    ADD UNIQUE KEY uk_user_trait (user_id, trait);
