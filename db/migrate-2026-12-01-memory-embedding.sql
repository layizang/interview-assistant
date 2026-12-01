-- 2026-12-01：用户记忆（user_memory）向量检索
-- 旧记忆向量留空，第一次向量检索时惰性补算；未配置 embedding 时仍走 ngram + LIKE。

USE interview_assistant;

ALTER TABLE user_memory
    ADD COLUMN embedding       JSON        NULL COMMENT '内容向量' AFTER keywords,
    ADD COLUMN embedding_model VARCHAR(64) NULL COMMENT '生成向量的模型' AFTER embedding,
    ADD COLUMN embedding_dim   SMALLINT    NULL COMMENT '向量维度' AFTER embedding_model;
