-- ============================================================
--  AI 面试助手 · 第一阶段数据库设计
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
--    reference_answer 为空 = 冷启动，由 AI 现场生成后回填
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `question`;
CREATE TABLE `question` (
    id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    title            VARCHAR(200)    NOT NULL             COMMENT '题目',
    content          TEXT            NOT NULL             COMMENT '题干详情',
    category         VARCHAR(32)     NOT NULL DEFAULT ''  COMMENT '分类：Java/MySQL/Redis/算法/项目',
    difficulty       TINYINT         NOT NULL DEFAULT 2   COMMENT '1易 2中 3难',
    source           VARCHAR(64)     NOT NULL DEFAULT ''  COMMENT '来源：公司/面经',
    reference_answer MEDIUMTEXT      NULL                 COMMENT '参考答案，冷启动为空',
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
    ai_answer         MEDIUMTEXT      NOT NULL        COMMENT 'AI 给出的参考回答',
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
-- 8. 用户行为（收藏 / 点赞）
--    uk 保证幂等：同一个人对同一个目标同一种行为只能有一条
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `user_action`;
CREATE TABLE `user_action` (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id     BIGINT UNSIGNED NOT NULL,
    target_type TINYINT         NOT NULL COMMENT '1题目 2作答 3分享帖',
    target_id   BIGINT UNSIGNED NOT NULL,
    action_type TINYINT         NOT NULL COMMENT '1收藏 2点赞',
    create_time DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_target_action (user_id, target_type, target_id, action_type),
    KEY idx_target (target_type, target_id, action_type)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='用户行为';

-- ------------------------------------------------------------
-- 9. 分享帖（把一次作答的「题目 + AI 分析」发布到社区）
--    注意：不存在"删除再重建"，取消分享 = deleted 置 1，重新分享 = 恢复原记录。
--    所以 uk_answer 可以直接加在 answer_id 上，天然幂等。
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `post`;
CREATE TABLE `post` (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id         BIGINT UNSIGNED NOT NULL                COMMENT '发布者',
    answer_id       BIGINT UNSIGNED NOT NULL                COMMENT '来源作答（一份作答只能发一篇）',
    question_id     BIGINT UNSIGNED NOT NULL                COMMENT '冗余，便于按题目聚合',
    title           VARCHAR(200)    NOT NULL                COMMENT '默认取题目标题，可改',
    excerpt         VARCHAR(300)    NOT NULL DEFAULT ''     COMMENT '列表页摘要，发布时截取',
    content_snapshot JSON           NOT NULL                COMMENT '发布时快照：题干/AI答案/四维度/gaps/nextAction/(可选)我的作答',
    share_my_answer TINYINT         NOT NULL DEFAULT 0      COMMENT '是否公开了你的作答原文',
    like_count      INT             NOT NULL DEFAULT 0      COMMENT '冗余计数',
    comment_count   INT             NOT NULL DEFAULT 0      COMMENT '冗余计数',
    status          TINYINT         NOT NULL DEFAULT 1      COMMENT '1正常 0下架',
    deleted         TINYINT         NOT NULL DEFAULT 0      COMMENT '1=已取消分享',
    create_time     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_answer (answer_id)                        COMMENT '一份作答只对应一篇帖子，重复分享=恢复',
    KEY idx_user_time (user_id, create_time),
    KEY idx_create_time (create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='分享帖';

-- ------------------------------------------------------------
-- 10. 评论（只做一层，不做楼中楼）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `comment`;
CREATE TABLE `comment` (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    post_id     BIGINT UNSIGNED NOT NULL,
    user_id     BIGINT UNSIGNED NOT NULL,
    content     VARCHAR(500)    NOT NULL,
    status      TINYINT         NOT NULL DEFAULT 1 COMMENT '1正常 0折叠',
    deleted     TINYINT         NOT NULL DEFAULT 0,
    create_time DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_post_time (post_id, create_time),
    KEY idx_user_time (user_id, create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='评论';

-- ------------------------------------------------------------
-- 可选（W4 讲全文检索时再打开，需要 ngram 分词器）
-- ------------------------------------------------------------
-- ALTER TABLE `question` ADD FULLTEXT KEY ft_title_content (title, content) WITH PARSER ngram;
