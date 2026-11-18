-- ============================================================
--  AI 面试助手 · 第一阶段测试数据
--  前置：先执行 schema.sql 重建表结构
--  执行：mysql -uroot -p --default-character-set=utf8mb4 < seed.sql
--
--  测试账号（两个账号密码相同）：
--    tester / abc12345
--    demo   / abc12345
-- ============================================================

SET NAMES utf8mb4;
USE interview_assistant;

-- ------------------------------------------------------------
-- 用户
-- ------------------------------------------------------------
INSERT INTO `user` (id, username, password_hash, nickname, avatar, status, deleted, create_time)
VALUES (1, 'tester', '$2a$10$/.SHMmsA0g2hglinUwB0IOV6.vuG9i/Q0Z4acVNCYrEqQK443cJsG', '测试同学', '', 1, 0, NOW() - INTERVAL 30 DAY),
       (2, 'demo',   '$2a$10$/.SHMmsA0g2hglinUwB0IOV6.vuG9i/Q0Z4acVNCYrEqQK443cJsG', '演示账号', '', 1, 0, NOW() - INTERVAL 20 DAY);

-- ------------------------------------------------------------
-- 标签（use_count 与下方 question_tag 的引用数严格一致）
-- ------------------------------------------------------------
INSERT INTO tag (id, name, use_count, create_time)
VALUES (1, '并发',   2, NOW() - INTERVAL 30 DAY),
       (2, 'JVM',    3, NOW() - INTERVAL 30 DAY),
       (3, 'MySQL',  2, NOW() - INTERVAL 30 DAY),
       (4, 'Redis',  2, NOW() - INTERVAL 30 DAY),
       (5, 'Spring', 2, NOW() - INTERVAL 30 DAY),
       (6, '算法',   1, NOW() - INTERVAL 30 DAY),
       (7, '项目',   1, NOW() - INTERVAL 30 DAY);

-- ------------------------------------------------------------
-- 题目
-- ------------------------------------------------------------
INSERT INTO question (id, title, content, category, difficulty, source, answer_count, status, deleted, create_time)
VALUES (1, 'synchronized 的锁升级过程',
        '请描述 synchronized 从偏向锁到轻量级锁再到重量级锁的升级过程，并说明每一步触发的条件。',
        'Java', 2, '字节一面', 2, 1, 0, NOW() - INTERVAL 12 DAY),
       (2, 'JVM 内存区域划分',
        'JVM 运行时数据区有哪些？哪些线程私有、哪些线程共享？各自可能抛出什么异常？',
        'Java', 2, '美团一面', 0, 1, 0, NOW() - INTERVAL 11 DAY),
       (3, '类加载过程与双亲委派',
        '描述类加载的五个阶段，并解释双亲委派模型的作用以及如何打破它。',
        'Java', 2, '阿里一面', 1, 1, 0, NOW() - INTERVAL 10 DAY),
       (4, 'MySQL 索引为什么选择 B+ 树',
        '对比 B 树、B+ 树和哈希索引，说明 InnoDB 选择 B+ 树作为索引结构的原因。',
        'MySQL', 2, '腾讯一面', 1, 1, 0, NOW() - INTERVAL 9 DAY),
       (5, 'MVCC 的实现原理',
        '解释 undo log、Read View 和隐藏字段如何配合实现 MVCC，并说明 RR 与 RC 的区别。',
        'MySQL', 3, '字节二面', 0, 1, 0, NOW() - INTERVAL 8 DAY),
       (6, 'Redis 缓存穿透、击穿、雪崩的区别与解决方案',
        '分别说明三种缓存异常的含义、触发场景和对应的解决方案。',
        'Redis', 2, '小红书一面', 1, 1, 0, NOW() - INTERVAL 7 DAY),
       (7, 'Redis 持久化 RDB 与 AOF',
        '对比 RDB 和 AOF 的优缺点、触发时机，以及混合持久化解决了什么问题。',
        'Redis', 2, '百度一面', 0, 1, 0, NOW() - INTERVAL 6 DAY),
       (8, 'Spring Bean 生命周期',
        '从实例化到销毁，描述 Bean 生命周期的关键扩展点和执行顺序。',
        'Java', 2, '京东一面', 0, 1, 0, NOW() - INTERVAL 5 DAY),
       (9, 'Spring 如何解决循环依赖',
        '解释三级缓存如何解决单例 Bean 的循环依赖，并说明哪些情况解决不了。',
        'Java', 3, '阿里二面', 0, 1, 0, NOW() - INTERVAL 4 DAY),
       (10, '手写快速排序并分析复杂度',
        '实现快速排序，说明平均与最坏时间复杂度，以及如何避免最坏情况。',
        '算法', 2, '面经', 0, 1, 0, NOW() - INTERVAL 3 DAY),
       (11, '项目中如何保证接口幂等',
        '结合你做过的项目，说明幂等键、唯一索引、状态机三种方案的适用场景。',
        '项目', 3, '面经', 0, 1, 0, NOW() - INTERVAL 2 DAY),
       (12, 'ThreadLocal 为什么会内存泄漏',
        '从 ThreadLocalMap 的引用关系解释泄漏原因，以及 remove() 为什么必须调用。',
        'Java', 2, '滴滴一面', 0, 1, 0, NOW() - INTERVAL 1 DAY);

-- ------------------------------------------------------------
-- 题目-标签关联
-- ------------------------------------------------------------
INSERT INTO question_tag (question_id, tag_id, create_time)
VALUES (1, 1, NOW() - INTERVAL 12 DAY),   -- synchronized -> 并发
       (12, 1, NOW() - INTERVAL 1 DAY),   -- ThreadLocal -> 并发
       (2, 2, NOW() - INTERVAL 11 DAY),   -- JVM 内存 -> JVM
       (3, 2, NOW() - INTERVAL 10 DAY),   -- 类加载 -> JVM
       (12, 2, NOW() - INTERVAL 1 DAY),   -- ThreadLocal -> JVM
       (4, 3, NOW() - INTERVAL 9 DAY),    -- B+ 树 -> MySQL
       (5, 3, NOW() - INTERVAL 8 DAY),    -- MVCC -> MySQL
       (6, 4, NOW() - INTERVAL 7 DAY),    -- 缓存三兄弟 -> Redis
       (7, 4, NOW() - INTERVAL 6 DAY),    -- 持久化 -> Redis
       (8, 5, NOW() - INTERVAL 5 DAY),    -- Bean 生命周期 -> Spring
       (9, 5, NOW() - INTERVAL 4 DAY),    -- 循环依赖 -> Spring
       (10, 6, NOW() - INTERVAL 3 DAY),   -- 快排 -> 算法
       (11, 7, NOW() - INTERVAL 2 DAY);   -- 幂等 -> 项目

-- ------------------------------------------------------------
-- 作答
--   tester：1 已出评、4 已出评、6 已提交、10 草稿、3 评估失败
--   demo  ：1 已提交（用来验证 myAnswerStatus 按用户隔离）
-- ------------------------------------------------------------
INSERT INTO answer (id, question_id, user_id, content, ai_answer, status, word_count, submit_time, evaluate_time, deleted, create_time)
VALUES (1, 1, 1,
        'synchronized 有三种锁状态。对象刚创建时是无锁，第一次进入同步块会偏向当前线程，在对象头 Mark Word 里记录线程 id。当第二个线程来竞争时，偏向锁撤销，升级为轻量级锁，线程在自己的栈帧里创建 Lock Record，通过 CAS 把 Mark Word 指向它，失败就自旋。自旋超过一定次数或者有第三个线程竞争，就升级为重量级锁，线程进入 Monitor 的等待队列，由操作系统调度。升级过程不可逆。',
        '可以先给结论：synchronized 的锁升级是单向的，路径为无锁 → 偏向锁 → 轻量级锁 → 重量级锁。偏向锁解决的是"同一个线程反复进入"的开销，在 Mark Word 里存线程 id；轻量级锁解决的是"少量线程交替执行"，用 CAS + 自旋避免用户态到内核态的切换；重量级锁解决的是"真正并发竞争"，依赖 Monitor 和操作系统互斥量。补充两点：JDK 15 起偏向锁默认关闭并已废弃；锁升级不可逆，但重量级锁在竞争消失后不会降级。',
        2, 210, NOW() - INTERVAL 2 DAY, NOW() - INTERVAL 2 DAY, 0, NOW() - INTERVAL 3 DAY),
       (2, 4, 1,
        'B+ 树只有叶子节点存数据，非叶子节点只存索引，所以同样大小的页能放更多索引项，树高更低，磁盘 IO 更少。叶子节点之间用链表连接，范围查询很快。B 树每个节点都存数据，扇出小，树更高。哈希索引只适合等值查询，不支持范围和排序。',
        '核心是三个对比：第一，B+ 树非叶子节点不存数据行，扇出更大，三层就能支撑千万级数据；第二，数据全部在叶子节点且用双向链表连接，范围查询和排序只需顺序扫链表；第三，InnoDB 的页大小 16KB，B+ 树的节点大小与页对齐，一次 IO 读一个节点。哈希索引 O(1) 等值查询更快，但不支持范围、排序和最左前缀，所以只用于等值场景。',
        2, 96, NOW() - INTERVAL 1 DAY, NOW() - INTERVAL 1 DAY, 0, NOW() - INTERVAL 2 DAY),
       (3, 6, 1,
        '穿透是查不存在的数据，缓存和数据库都没有。击穿是热点 key 过期，大量请求打到数据库。雪崩是大量 key 同时过期。解决方案分别是布隆过滤器、互斥锁、过期时间加随机值。',
        NULL, 1, 78, NOW() - INTERVAL 3 HOUR, NULL, 0, NOW() - INTERVAL 4 HOUR),
       (4, 10, 1,
        '选一个基准值，把小于它的放左边，大于它的放右边，然后递归处理两边。',
        NULL, 0, 32, NULL, NULL, 0, NOW() - INTERVAL 1 HOUR),
       (5, 3, 1,
        '类加载分为加载、验证、准备、解析、初始化五个阶段，双亲委派是先让父加载器加载。',
        NULL, 3, 41, NOW() - INTERVAL 1 DAY, NULL, 0, NOW() - INTERVAL 1 DAY),
       (6, 1, 2,
        '偏向锁是在对象头记录线程 id，轻量级锁用 CAS 和自旋，重量级锁用 Monitor。',
        NULL, 1, 38, NOW() - INTERVAL 6 HOUR, NULL, 0, NOW() - INTERVAL 7 HOUR);

-- ------------------------------------------------------------
-- AI 评估结果（只给两份已出评的作答）
-- ------------------------------------------------------------
INSERT INTO answer_evaluation (id, answer_id, llm_call_id, tech_level, logic_level, depth_level, expression_level,
                               gaps, next_action, raw_result, prompt_version, create_time)
VALUES (1, 1, 1, 4, 3, 2, 4,
        '["未提及 JDK 15 起偏向锁默认关闭","未说明锁升级不可逆"]',
        '下次答锁相关题先给时间线，再补底层原因和版本变化',
        '{"tech":4,"logic":3,"depth":2,"expression":4,"gaps":["未提及 JDK 15 起偏向锁默认关闭","未说明锁升级不可逆"]}',
        'v1', NOW() - INTERVAL 2 DAY),
       (2, 2, 2, 3, 4, 3, 3,
        '["未提到页大小与节点对齐","没有说明聚簇索引和二级索引的区别"]',
        '补 InnoDB 页结构和聚簇索引，再答一次',
        '{"tech":3,"logic":4,"depth":3,"expression":3,"gaps":["未提到页大小与节点对齐","没有说明聚簇索引和二级索引的区别"]}',
        'v1', NOW() - INTERVAL 1 DAY);

-- ------------------------------------------------------------
-- LLM 调用记录（与上面两份评估对应）
-- ------------------------------------------------------------
INSERT INTO llm_call_log (id, biz_type, biz_id, user_id, model, prompt_version,
                          request_json, response_raw, prompt_tokens, completion_tokens,
                          cost, latency_ms, status, error_msg, create_time)
VALUES (1, 'EVALUATE_ANSWER', 1, 1, 'deepseek-chat', 'v1',
        '{"model":"deepseek-chat","messages":[{"role":"system","content":"你是面试官"},{"role":"user","content":"评价这份 synchronized 作答"}]}',
        '{"tech":4,"logic":3,"depth":2,"expression":4}',
        860, 320, 0.002140, 2380, 1, '', NOW() - INTERVAL 2 DAY),
       (2, 'EVALUATE_ANSWER', 2, 1, 'deepseek-chat', 'v1',
        '{"model":"deepseek-chat","messages":[{"role":"system","content":"你是面试官"},{"role":"user","content":"评价这份 B+ 树作答"}]}',
        '{"tech":3,"logic":4,"depth":3,"expression":3}',
        790, 280, 0.001930, 2110, 1, '', NOW() - INTERVAL 1 DAY);

-- ------------------------------------------------------------
-- 收藏（tester 收藏了 2、5、9 三道题）
-- ------------------------------------------------------------
INSERT INTO user_action (user_id, target_type, target_id, action_type, create_time)
VALUES (1, 1, 2, 1, NOW() - INTERVAL 5 DAY),
       (1, 1, 5, 1, NOW() - INTERVAL 3 DAY),
       (1, 1, 9, 1, NOW() - INTERVAL 1 DAY);
