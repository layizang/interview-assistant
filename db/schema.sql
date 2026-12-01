-- ============================================================
--  AI 面试助手 · 数据库设计（第一阶段 + AI 助手）
--  MySQL 8.0.34 / InnoDB / utf8mb4
--  设计原则见同目录 design-notes.md
--  执行方式：mysql -uroot -p < schema.sql
-- ============================================================

CREATE DATABASE IF NOT EXISTS interview_assistant
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

USE interview_assistant;

-- ------------------------------------------------------------
-- 1. 用户
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `user`;
CREATE TABLE `user` (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '用户id',
    username      VARCHAR(32)     NOT NULL                COMMENT '登录名',
    password_hash VARCHAR(100)    NOT NULL                COMMENT 'BCrypt 密文，绝不存明文',
    nickname      VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '昵称',
    avatar        VARCHAR(255)    NOT NULL DEFAULT ''     COMMENT '头像url',
    status        TINYINT         NOT NULL DEFAULT 1      COMMENT '1正常 0禁用',
    deleted       TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除 0未删 1已删',
    create_time   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='用户';

-- ------------------------------------------------------------
-- 2. 题目（面经题 / 八股题）
--    不存题目级参考答案：预置答案不个性化，改由评估阶段针对本次作答生成
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `question`;
CREATE TABLE `question` (
    id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    title            VARCHAR(200)    NOT NULL             COMMENT '题目',
    content          TEXT            NOT NULL             COMMENT '题干详情',
    category         VARCHAR(32)     NOT NULL DEFAULT ''  COMMENT '分类：Java/MySQL/Redis/算法/项目',
    difficulty       TINYINT         NOT NULL DEFAULT 2   COMMENT '1易 2中 3难',
    source           VARCHAR(64)     NOT NULL DEFAULT ''  COMMENT '来源：公司/面经',
    answer_count     INT             NOT NULL DEFAULT 0   COMMENT '作答次数（冗余计数）',
    status           TINYINT         NOT NULL DEFAULT 1   COMMENT '1上架 0下架',
    deleted          TINYINT         NOT NULL DEFAULT 0,
    create_time      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_category_difficulty (category, difficulty),
    KEY idx_create_time (create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='题目';

-- ------------------------------------------------------------
-- 3. 标签 + 4. 题目标签关联
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `tag`;
CREATE TABLE `tag` (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    name        VARCHAR(32)     NOT NULL,
    use_count   INT             NOT NULL DEFAULT 0 COMMENT '被引用次数（冗余计数）',
    create_time DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='标签';

DROP TABLE IF EXISTS `question_tag`;
CREATE TABLE `question_tag` (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    question_id BIGINT UNSIGNED NOT NULL,
    tag_id      BIGINT UNSIGNED NOT NULL,
    create_time DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_question_tag (question_id, tag_id),
    KEY idx_tag (tag_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='题目-标签关联';

-- ------------------------------------------------------------
-- 5. 作答（盲评锁状态机：草稿 → 提交锁定 → 已出评）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `answer`;
CREATE TABLE `answer` (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    question_id   BIGINT UNSIGNED NOT NULL,
    user_id       BIGINT UNSIGNED NOT NULL,
    content       MEDIUMTEXT      NOT NULL             COMMENT '用户作答原文',
    ai_answer     MEDIUMTEXT      NULL                 COMMENT 'AI 针对本次作答生成的参考回答，评估成功后回填',
    status        TINYINT         NOT NULL DEFAULT 0   COMMENT '0草稿 1已提交锁定 2已出评 3评估失败',
    word_count    INT             NOT NULL DEFAULT 0   COMMENT '字符数，用于低质量作答预警',
    submit_time   DATETIME(3)     NULL                 COMMENT '提交时间，一提交即不可改',
    evaluate_time DATETIME(3)     NULL,
    deleted       TINYINT         NOT NULL DEFAULT 0,
    create_time   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_user_question (user_id, question_id, create_time),
    KEY idx_status_submit (status, submit_time) COMMENT '异步评估任务扫表用'
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='用户作答';

-- ------------------------------------------------------------
-- 6. AI 评估结果（四维度拆成列，才能按维度做统计归因）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `answer_evaluation`;
CREATE TABLE `answer_evaluation` (
    id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    answer_id         BIGINT UNSIGNED NOT NULL,
    llm_call_id       BIGINT UNSIGNED NULL            COMMENT '产出这份结果的调用id，可回溯成本',
    tech_level        TINYINT         NOT NULL        COMMENT '技术点覆盖 1~5',
    logic_level       TINYINT         NOT NULL        COMMENT '逻辑顺序 1~5',
    depth_level       TINYINT         NOT NULL        COMMENT '深度 1~5',
    expression_level  TINYINT         NOT NULL        COMMENT '表达 1~5',
    gaps              TEXT            NULL            COMMENT 'JSON数组：具体缺失点',
    next_action       VARCHAR(500)    NOT NULL DEFAULT '' COMMENT '下一步改进动作',
    raw_result        JSON            NOT NULL        COMMENT 'LLM 完整原始返回，改prompt后可与新结果对比',
    prompt_version    VARCHAR(20)     NOT NULL        COMMENT '产出这份结果的prompt版本',
    create_time       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_answer (answer_id)                  COMMENT '一份作答只保留最新一次评估',
    KEY idx_depth (depth_level),
    KEY idx_tech (tech_level)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='AI评估结果';

-- ------------------------------------------------------------
-- 7. LLM 调用记录（是功能表，不是日志：成本分析 + prompt 回归 + 排障都靠它）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `llm_call_log`;
CREATE TABLE `llm_call_log` (
    id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    biz_type          VARCHAR(32)     NOT NULL       COMMENT 'EVALUATE_ANSWER / GENERATE_QUESTION',
    biz_id            BIGINT UNSIGNED NULL           COMMENT '关联业务id',
    user_id           BIGINT UNSIGNED NULL,
    model             VARCHAR(64)     NOT NULL       COMMENT '模型名，便于换模型后对比',
    prompt_version    VARCHAR(20)     NOT NULL,
    request_json      MEDIUMTEXT      NOT NULL       COMMENT '完整请求，含system/user prompt',
    response_raw      MEDIUMTEXT      NULL           COMMENT '模型原始返回，不裁剪',
    prompt_tokens     INT             NOT NULL DEFAULT 0,
    completion_tokens INT             NOT NULL DEFAULT 0,
    cost              DECIMAL(10, 6)  NOT NULL DEFAULT 0 COMMENT '金额（元）',
    latency_ms        INT             NOT NULL DEFAULT 0,
    status            TINYINT         NOT NULL DEFAULT 0 COMMENT '0调用中 1成功 2失败',
    error_msg         VARCHAR(500)    NOT NULL DEFAULT '',
    create_time       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_biz (biz_type, biz_id),
    KEY idx_create_time (create_time),
    KEY idx_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='LLM调用记录';

-- ------------------------------------------------------------
-- 8. 用户行为（当前仅收藏）
--    uk 保证幂等：同一个人对同一个目标同一种行为只能有一条
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `user_action`;
CREATE TABLE `user_action` (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id     BIGINT UNSIGNED NOT NULL,
    target_type TINYINT         NOT NULL COMMENT '1题目 2作答',
    target_id   BIGINT UNSIGNED NOT NULL,
    action_type TINYINT         NOT NULL COMMENT '1收藏',
    create_time DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_target_action (user_id, target_type, target_id, action_type),
    KEY idx_target (target_type, target_id, action_type)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='用户行为';

-- ------------------------------------------------------------
-- 9. AI 助手会话（第二阶段）
--    物理删除：删会话时连同消息一起删，聊天记录不做逻辑删除
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `conversation`;
CREATE TABLE `conversation` (
    id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id           BIGINT UNSIGNED NOT NULL,
    title             VARCHAR(60)     NOT NULL DEFAULT '新对话' COMMENT '首条用户消息的前20字',
    last_message_time DATETIME(3)     NULL             COMMENT '最后一条消息时间，列表排序用',
    last_archived_message_id BIGINT UNSIGNED NULL     COMMENT '归档水位：已归档到的最后一条消息 id',
    create_time       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_user_last (user_id, last_message_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='助手会话';

-- ------------------------------------------------------------
-- 10. 助手消息
--    assistant 消息生成成功后才插入；失败只留用户消息
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `message`;
CREATE TABLE `message` (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    conversation_id BIGINT UNSIGNED NOT NULL,
    user_id         BIGINT UNSIGNED NOT NULL             COMMENT '冗余，便于越权校验与按用户清理',
    role            VARCHAR(16)     NOT NULL             COMMENT 'user / assistant',
    content         MEDIUMTEXT      NOT NULL             COMMENT '消息正文',
    llm_call_id     BIGINT UNSIGNED NULL                 COMMENT 'assistant 消息对应的调用记录',
    prompt_version  VARCHAR(20)     NOT NULL DEFAULT ''  COMMENT 'assistant 消息产出所用 prompt 版本',
    create_time     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_conv_id (conversation_id, id),
    KEY idx_user_time (user_id, create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='助手消息';

-- ------------------------------------------------------------
-- 11. 用户 AI 人格配置（1:1，与 user 表分开）
--     存结构化字段，不存拼好的整段 prompt
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `user_ai_profile`;
CREATE TABLE `user_ai_profile` (
    user_id       BIGINT UNSIGNED NOT NULL,
    call_me       VARCHAR(32)     NOT NULL DEFAULT ''  COMMENT 'AI 对用户的称呼',
    background    VARCHAR(300)    NOT NULL DEFAULT ''  COMMENT '用户自述/目标岗位',
    tone_extra    VARCHAR(200)    NOT NULL DEFAULT ''  COMMENT '语气补充',
    persona_extra VARCHAR(300)    NOT NULL DEFAULT ''  COMMENT '人设补充',
    create_time   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='用户AI人格配置';

-- ------------------------------------------------------------
-- 12. 用户知识片段（RAG v1 的数据底座）
--     每题一条，重复作答覆盖；不是向量库，检索走 SQL
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `user_knowledge`;
CREATE TABLE `user_knowledge` (
    id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id          BIGINT UNSIGNED NOT NULL,
    question_id      BIGINT UNSIGNED NOT NULL,
    source_answer_id BIGINT UNSIGNED NULL             COMMENT '产出这条片段的作答id',
    title            VARCHAR(200)    NOT NULL DEFAULT '' COMMENT '题目快照，避免每次联表',
    tags             JSON            NULL             COMMENT '标签名数组，检索用 JSON_CONTAINS',
    summary          VARCHAR(1000)   NOT NULL DEFAULT '' COMMENT '规则拼装的摘要（v1）',
    tech_level       TINYINT         NOT NULL DEFAULT 0,
    logic_level      TINYINT         NOT NULL DEFAULT 0,
    depth_level      TINYINT         NOT NULL DEFAULT 0,
    expression_level TINYINT         NOT NULL DEFAULT 0,
    gaps             TEXT            NULL             COMMENT 'JSON数组，来自最近一次评估',
    next_action      VARCHAR(500)    NOT NULL DEFAULT '',
    create_time      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_question (user_id, question_id),
    KEY idx_user_update (user_id, update_time),
    FULLTEXT KEY ft_title_summary (title, summary) WITH PARSER ngram
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='用户知识片段';

-- ------------------------------------------------------------
-- 可选（W4 讲全文检索时再打开，需要 ngram 分词器）
-- ------------------------------------------------------------
-- ALTER TABLE `question` ADD FULLTEXT KEY ft_title_content (title, content) WITH PARSER ngram;

-- ------------------------------------------------------------
-- 13. 会话归档批次（第二阶段：记忆归档）
--     一次归档一行；status=0 处理中，成功后推进 conversation 水位
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `conversation_archive`;
CREATE TABLE `conversation_archive` (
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

-- ------------------------------------------------------------
-- 14. 用户长期记忆条目（归档产物，用户不可见，只参与检索）
--     category: STUDY / PERSONAL / CHAT（情绪并入 CHAT）
--     删会话不删记忆，conversation_id 仅溯源
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `user_memory`;
CREATE TABLE `user_memory` (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id         BIGINT UNSIGNED NOT NULL,
    conversation_id BIGINT UNSIGNED NOT NULL             COMMENT '来源会话，仅溯源',
    archive_id      BIGINT UNSIGNED NOT NULL             COMMENT '所属归档批次',
    category        VARCHAR(16)     NOT NULL             COMMENT 'STUDY / PERSONAL / CHAT',
    content         VARCHAR(1000)   NOT NULL             COMMENT '一条可独立检索的记忆',
    keywords        JSON            NULL                 COMMENT '关键词数组',
    embedding       JSON            NULL                 COMMENT '内容向量，未配置 embedding 时为空',
    embedding_model VARCHAR(64)     NULL                 COMMENT '生成向量的模型',
    embedding_dim   SMALLINT        NULL                 COMMENT '向量维度',
    create_time     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_user_category (user_id, category, create_time),
    KEY idx_archive (archive_id),
    FULLTEXT KEY ft_content (content) WITH PARSER ngram
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='用户长期记忆条目';

-- ------------------------------------------------------------
-- 15. AI 对用户的画像判断（多行、每条一句，可删不可改）
--     与 user_ai_profile（用户自述）分开；冲突时人格优先
--     v3：多次印证才生效。confirmed=0 是隐藏候选，必须达 confirm-count 才可见
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `user_impression`;
CREATE TABLE `user_impression` (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id         BIGINT UNSIGNED NOT NULL,
    trait           VARCHAR(32)     NOT NULL             COMMENT '特征标签，跨批次匹配用',
    content         VARCHAR(50)     NOT NULL             COMMENT '一句对用户的判断，AI 推断',
    hit_count       INT             NOT NULL DEFAULT 1   COMMENT '被归档批次印证次数',
    confirmed       TINYINT         NOT NULL DEFAULT 0   COMMENT '0 候选（隐藏）/ 1 已印证（可见）',
    last_seen_time  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '最近一次被印证时间',
    embedding       JSON            NULL                 COMMENT '特征向量，未配置 embedding 时为空',
    embedding_model VARCHAR(64)     NULL                 COMMENT '生成向量的模型',
    embedding_dim   SMALLINT        NULL                 COMMENT '向量维度',
    favorite        TINYINT         NOT NULL DEFAULT 0   COMMENT '用户收藏：0 否 / 1 是',
    favorite_time   DATETIME(3)     NULL                 COMMENT '收藏时间，取消收藏时置 NULL',
    create_time     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_trait (user_id, trait),
    KEY idx_user (user_id, id),
    KEY idx_user_confirmed (user_id, confirmed),
    KEY idx_user_fav (user_id, favorite, favorite_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='AI 对用户的画像判断';

-- ------------------------------------------------------------
-- 16. 用户 LLM API 配置（一人一份，key 加密存储）
--     不做部署者全局 key；未配置的用户 AI 功能返回 400
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `user_llm_config`;
CREATE TABLE `user_llm_config` (
    user_id                 BIGINT UNSIGNED NOT NULL,
    base_url                VARCHAR(255)    NOT NULL DEFAULT '' COMMENT 'OpenAI 兼容端点，如 https://api.deepseek.com',
    api_key_cipher          VARCHAR(1024)   NOT NULL DEFAULT '' COMMENT 'AES-GCM 加密后的 key，不存明文',
    model                   VARCHAR(100)    NOT NULL DEFAULT '' COMMENT '模型名，如 deepseek-flash',
    embedding_base_url      VARCHAR(255)    NOT NULL DEFAULT '' COMMENT 'embedding 端点，空表示未配置',
    embedding_api_key_cipher VARCHAR(1024)  NOT NULL DEFAULT '' COMMENT '加密后的 embedding key',
    embedding_model         VARCHAR(100)    NOT NULL DEFAULT '' COMMENT 'embedding 模型名',
    create_time             DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time             DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='用户 LLM 与 embedding API 配置';
