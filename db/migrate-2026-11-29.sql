-- 2026-11-29：AI 画像支持用户收藏
-- 收藏的画像每次聊天必带（上限 assistant.impression.favorite-max），
-- 未收藏的每次随机带 assistant.impression.random-count 条。

USE interview_assistant;

ALTER TABLE user_impression
    ADD COLUMN favorite      TINYINT     NOT NULL DEFAULT 0 COMMENT '用户收藏：0 否 / 1 是' AFTER content,
    ADD COLUMN favorite_time DATETIME(3) NULL                 COMMENT '收藏时间，取消收藏时置 NULL' AFTER favorite,
    ADD KEY idx_user_fav (user_id, favorite, favorite_time);
