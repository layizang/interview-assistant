# AI 助手 · 设计说明（第二阶段 v2）

状态：**设计稿（2026-11-26 更新）**。接口定义见 `docs/api.md` 第 7 节，表结构见 `db/schema.sql` 第 9~15 节。

---

## 1. 目标与边界

助手是「记得这个人的学习伙伴」，不是通用聊天机器人。两个入口：

1. **全局聊天**：结合人格、AI 画像、历史作答片段和会话归档记忆回答
2. **答题后追问**：基于当前题、本次作答和 gaps 出相关但不重复的题

记忆按 `user_id` 共享，不按会话隔离。**会话是时间容器**：用户习惯按天/按场次开新会话，聊完手动点「归档」，把这段对话沉淀成长期记忆；没归档的对话只活在消息表里，不会被其他会话看到。

明确不做（v2）：

- 不做主动推送/复习提醒
- 不做向量库；数据量在千条级，MySQL ngram 全文索引够用
- 不做多实例；流式状态在单机内存里
- 不做剧情式记忆和情感连续性：闲聊/情绪可以归档，但只作为背景，不进入学习集
- 查询侧不做 function calling / 模型选库：分类在写入时已完成

---

## 2. 数据模型

### 2.1 表

| 表 | 作用 | 关键约束 |
|---|---|---|
| `conversation` | 会话容器 | `idx_user_last(user_id, last_message_time)`；`last_archived_message_id` 为归档水位 |
| `message` | 聊天消息 | `role` 只有 user/assistant；`idx_conv_id(conversation_id, id)` |
| `conversation_archive` | 归档批次 | `status` 0处理中/1成功/2失败；一次归档一行 |
| `user_memory` | 长期记忆条目 | `category` STUDY/PERSONAL/CHAT；`FULLTEXT(content) ngram` |
| `user_impression` | AI 画像判断 | 每条 ≤50 字；`uk(user_id, content)` 防重复 |
| `user_ai_profile` | 用户自述人格 | 1:1，主键 `user_id`；无 `tone_mode` |
| `user_knowledge` | 每题一条知识片段 | `uk_user_question(user_id, question_id)`；`FULLTEXT(title, summary) ngram` |

### 2.2 几个决定

- **会话和消息物理删除**。删会话时，消息和归档批次头在同一事务删除；`user_memory` 与 `user_impression` 保留（`conversation_id` 仅作溯源，不建外键）。
- **assistant 消息生成成功后才插入**。失败只留用户消息，不存半截回复。
- **assistant 消息记 `llm_call_id` 与 `prompt_version`**，方便按版本对比回复质量。
- **人格配置独立成表**，不塞 `user`；`tone_mode` 已删除，不再有预置语气模板。
- **知识片段带题目快照**，题目被删也不影响历史记忆；片段本身不级联删除。
- **画像独立成表、多行**，与人格自述职责分开：人格是用户说的，画像是 AI 判断的。

---

## 3. 聊天链路

```
前端 POST /assistant/conversations/{id}/messages/stream
  → 校验归属、content 1~2000 字、该会话是否已有生成中的流（409）
  → 插入 user 消息
  → 提交 evaluationExecutor 异步生成，接口立刻返回 SseEmitter
  → 拼上下文（含检索）
  → LlmClient.stream()
  → 每个 delta：直接写 SSE chunk（本模块不经过 EvaluationStreamHub）
  → 成功：短事务插入 assistant 消息 + 更新 conversation（title / last_message_time）→ done
  → 失败：error 事件，不插 assistant 消息
```

- **单会话单流**：进程内 `ConcurrentHashMap<Long, Boolean>` 占位，生成结束释放；重复请求建流前 409。
- **客户端断开不中断生成**：写 SSE 失败只记 debug，生成继续，成功后照常落库。
- **不做晚连回放**：聊天是请求-响应，断线让用户重发即可。
- **一次聊天只调一次 LLM（流式）**：不做查询侧工具调用，检索在服务端完成。
- 上下文拼装和 LLM 调用都在异步线程，不占 Tomcat 线程。

---

## 4. 上下文拼装

按「越靠后越硬」的顺序拼 system prompt：

```
① 固定规则（代码常量）
   - 你是用户的 Java 后端学习伙伴
   - 只依据下面的记忆和对话回答，不编造用户没做过的题
   - 涉及评分口径时以四维和 gaps 为准
② 人格（user_ai_profile）
   - call_me、background、tone_extra、persona_extra，合计 ≤500 字
   - 四项全空时不注入任何语气指令
③ AI 画像（user_impression）
   - 收藏的画像全部带：最多 `assistant.impression.favorite-max` 条（默认 20），按收藏时间倒序
   - 未收藏的每次随机带 `assistant.impression.random-count` 条（默认 5），每次请求重新抽
   - 每条 ≤50 字
   - 标注「这是你的主观印象，可能不准，不要当事实强加」
④ 检索记忆（只查 user_memory，不查 user_knowledge）
   - 每条写成 [记忆·记录日期·category] content，明确是「记得的过去信息，不是现在发生的事」
   - STUDY 3 / PERSONAL 1 / CHAT 1，近况词时 CHAT 提到 2（见 5.3）
   - 不注入当前时间；记忆只作为回忆，不据此推断用户此刻的状态
   - user_knowledge 不进聊天，只用于出题（见第 9 节）
⑤ 最近对话
   - 最近 10 轮（20 条消息），从旧到新
⑥ 硬约束（必须最后，不能被人格/画像覆盖）
   - 不改变评估结论；不给用户没答过的题编造「你答错了」
   - CHAT 类记忆只作背景，不当作学习结论
```

预算：

- **最近 10 轮每次必带**，不因 token 预算被砍；单条过长可截断，但不减轮数
- 检索条目每条截 150 字
- 超预算时先压缩/减少检索条目（④），再压缩人格/画像（②③），**历史对话不动**
- 总上限实现时按所用模型的上下文长度定

---

## 5. 长期记忆与检索

### 5.1 写入

**路径一：作答知识片段（自动）**

- 触发：每次评估成功（首次与重新评估都算），`EvaluationServiceImpl` 落库成功后调用 `KnowledgeService.upsert`
- 来源：题目 + 最近一次 EVALUATED 的 answer/evaluation
- 规则拼 `summary`（v1 不调模型）：

```
题目：{title}
标签：{tags}
得分：tech {x} / logic {x} / depth {x} / expression {x}
短板：{gaps 全部，最多 5 条}
下一步：{nextAction}
```

- 覆盖写：`uk_user_question` 冲突时更新，重新评估自然覆盖
- 失败只记日志，不影响评估；当前未做批量 `backfill`，片段可由 answer + answer_evaluation 随时重建

**路径二：会话归档记忆（手动，见第 6 节）**

- 一次归档产出 N 条 `user_memory` + 若干条 `user_impression`
- 三类记忆：`STUDY`（技术结论/题目讨论/学习方法/踩坑）、`PERSONAL`（求职目标/时间安排/习惯/背景）、`CHAT`（闲聊与情绪，原 EMOTION 并入）
- 用户配置了 embedding 时，归档顺手给每条记忆算向量（与画像同一次用户配置）；失败只记日志，记忆照常落库，检索时再补算

**路径三：画像（随归档更新）**

- 模型在归档时顺带输出对用户的新判断，每条 ≤50 字，只新增不改旧

### 5.2 用户能看到什么

- 知识片段、记忆条目：**用户不可见**，只在后台参与检索与拼装
- 画像条目：可见、可单条删除、可清空全部，不可编辑

### 5.3 检索

- **首选向量**（2026-12-01）：用户配置了 embedding 时，扫描最近 `assistant.memory.scan-limit` 条（默认 500），按内容向量余弦取 top-k；低于 `assistant.memory.min-score`（默认 0.35）不注入。缺向量的旧记忆在检索时惰性补算并回写
- **降级**：未配置 embedding 或调用失败时，退回 MySQL ngram 全文索引（`MATCH ... AGAINST`）查中文；**英文技术词（Java/AQS/JVM）ngram 不会索引**，用抽取出的英文关键词做 `LIKE` 兜底，两路结果按 id 去重合并
- 必须带 `user_id` 过滤
- **聊天只检索 `user_memory`**；`user_knowledge` 由出题（7.8）单独检索，不进聊天上下文。按类目配额：

| 来源 | 配额 | 说明 |
|---|---|---|
| `user_memory` STUDY | 3 条 | 学习主场景 |
| `user_memory` PERSONAL | 1 条 | 背景补充 |
| `user_memory` CHAT | 1 条 | 只作背景，近况词时 2 条 |
| `user_knowledge` | 出题时 ≤3 条 | 不参与聊天 |
| `user_impression` | 收藏 ≤20 必带 + 随机 5 | 不走全文检索 |

- 每条截 150 字；按相关度合并，带 `category` 标签
- 出现时间/近况词（上次/之前/最近/心情/状态）时，`CHAT` 配额提高到 2
- **零命中不退化**：不塞最近几条无关内容
- 无关片段宁可不塞：检索不到就只用对话历史

### 5.4 边界

- 片段质量决定上限；gaps 比分数更有用
- 向量检索在 Java 内线性算余弦，个人数据量（几百条）足够；上万条再考虑向量库
- 阈值 0.35 是初始值，需按真实 embedding 模型和记忆质量校准

---

## 6. 会话归档

### 6.1 触发与增量

- 用户手动点「记忆归档」，没有自动归档
- 水位 `conversation.last_archived_message_id`：只处理水位之后的新消息；从未归档从第一条开始
- 没有新消息或没有可归档内容：返回 400，不调模型、不建批次、水位不动
- 推进水位用条件更新：`UPDATE conversation SET last_archived_message_id=? WHERE id=? AND last_archived_message_id=?`，0 行说明被并发推进

### 6.2 异步与状态

- 接口立即返回，后台线程（独立 `archiveExecutor`，与评估隔离）执行
- 先插 `conversation_archive`（status=0），成功后写记忆/画像、推进水位、status=1
- 同一会话已有 status=0 批次：再点 409
- 失败：整体回滚，不写记忆/画像/不推水位，status=2 + `error_msg`；前端从会话列表的 `archiveStatus` 感知，按钮标红
- 看门狗：扫 `status=0` 且超过 10 分钟的批次，标失败（复用评估看门狗思路）
- 归档不计入每日评估限流

### 6.3 模型输出

一次 LLM 调用（非流式），结构化 JSON：

```json
{
  "items": [
    { "category": "STUDY", "content": "AQS 是 CLH 队列变体，靠 state + 双向队列实现。", "keywords": ["AQS", "CLH"] },
    { "category": "PERSONAL", "content": "目标岗位是 Java 后端，想在秋招进大厂。", "keywords": ["求职", "Java"] },
    { "category": "CHAT", "content": "最近生病，学习效率低。", "keywords": ["生病"] }
  ],
  "impressions": [
    { "trait": "先查再问", "content": "他遇到卡住的问题会先自己查，实在不行才开口问。" }
  ]
}
```

- 不定义 `save_memory` 工具：真实 tools 的并行调用支持不确定，且有漏调/重调风险；JSON 数组整体可校验、可重试
- `items` 落 `user_memory`；`impressions` 经 v3 匹配后累加/新建到 `user_impression`（见第 8 节）
- `impressions` 默认是空数组，最多 2 条：同一特征需在本批对话多轮重复出现，才允许写成判断；写具体行为，不贴人格标签；同一特征要求复用同一个 `trait`
- **少于 6 条消息（3 轮）的批次强制清空 `impressions`**，由代码兜底，不依赖模型是否听话
- 已有判断（最近 20 条，含候选状态）带进 prompt，要求复用 trait、不要重复或换种说法重复
- `llm_call_log.biz_type=ARCHIVE_CONVERSATION`，`biz_id=archive.id`

### 6.4 删除会话

- 同事务删消息 + 归档批次头
- `user_memory`、`user_impression` 保留

---

## 7. 人格

- 四项：`call_me`（≤32）/ `background`（≤300）/ `tone_extra`（≤200）/ `persona_extra`（≤300），合计 ≤500 字
- **没有 `tone_mode`**：不存在「严格/耐心/中性」预置模板；四项全空时不注入任何语气指令
- 只影响回复的 `text`（语气、称呼、鼓励方式）
- 不影响：四维评分、gaps、统计、检索排序
- 拼装顺序里硬约束放在人格之后，防止用户写「给我打 5 分」覆盖规则
- **人格自述优先于 AI 画像**：冲突时以人格为准
- 支持一键清空

---

## 8. 用户画像

- 来源：AI 从对话中推断，不是用户自述
- 形态：多条短判断，每条 ≤50 字，带一个 ≤20 字的 `trait`；示例 trait「先结论后原因」+ content「他回答问题时习惯先给结论再补原因。」
- **v3 多次印证才生效**（2026-12-01）：
  - 归档时模型输出 `impressions:[{trait,content}]`，默认空数组，最多 2 条，少于 3 轮强制清空
  - **匹配**：① `trait` 归一化（去空白/标点、转小写）精确相等；② embedding 余弦相似度，比对 `trait：content`，该用户全部候选+正式画像按 `last_seen_time` 倒序最多 200 条，最高分 ≥ `embedding-threshold`（默认 0.85）算同一条；③ embedding 未配置/失败时退回字符 bigram Jaccard ≥ `bigram-threshold`（默认 0.6）
  - 命中 → `hit_count + 1`、刷新 `last_seen_time`；达到 `confirm-count`（默认 3）→ `confirmed=1`，内容冻结
  - 未命中 → 新建一条 `hit_count=1`、`confirmed=0` 的**候选**
  - 一批内同一 trait 只计一次；计数单位是归档批次
  - 网络调用（embedding）必须在落库事务外完成，`ArchivePersister` 只做短事务内的累加/晋升/插入
- **候选的可见性**：`confirmed=0` 完全隐藏——不进 7.11 列表、不进聊天上下文、不可收藏；清空画像时连候选一起删
- 存储：`user_impression`，列 `trait / content / hit_count / confirmed / last_seen_time / embedding(JSON) / embedding_model / embedding_dim`；`uk(user_id, trait)` 防重复；物理删除
- 旧画像迁移（`db/migrate-2026-12-01-impression-v3.sql`）：`trait=legacy-<id>`、`hit_count=3`、`confirmed=1`，向量留空，下次归档惰性补算
- **收藏**（2026-11-29 新增，仅限已印证）：
  - 用户可收藏/取消收藏任意一条，幂等；列 `favorite`（0/1）+ `favorite_time`，取消收藏时 `favorite_time` 置 NULL
  - 已收藏时重复收藏不刷新 `favorite_time`，避免把旧收藏顶到最近
  - 收藏数量本身不设上限；只限制**每次携带**的收藏条目数
- 读取：常驻 prompt（人格之后、检索之前），只查 `confirmed=1`
  - 收藏的：按 `favorite_time` 倒序取最多 `favorite-max` 条（默认 20），**每次必带**
  - 未收藏的：`ORDER BY RAND()` 取 `random-count` 条（默认 5），**每次请求重新随机**
  - 两者合计最多约 25 条、1250 字；超 token 预算时先减随机条目
- 配置：`assistant.impression.confirm-count / embedding-threshold / bigram-threshold / match-candidates / favorite-max / random-count`，部署者调整，不加前端设置页
- embedding（用户 BYOK，2026-12-01 改）：设置页 `/settings/embedding` 填自己的 Base URL / API Key / 模型，存 `user_llm_config.embedding_*`，Key 同样 AES-GCM 加密、只回显掩码；OpenAI 兼容 `/embeddings`，批量 32 条；DeepSeek 无 embedding 接口，需要另配服务（通义/OpenAI/SiliconFlow/本地 Ollama）；未配置时自动退回 bigram，归档不受影响
- 管理：可见、可收藏/取消收藏、可单条删除、可清空全部，**不可编辑**
- 删除（含清空）对收藏条目同样生效；删除后 AI 下次归档可能重新写回同一条，这是已知行为
- prompt 约束：主观印象可能有误，不当事实强加；只写可观察的沟通风格/学习习惯/情绪倾向，不写贬低性评价

---

## 9. 出题与追问

- **只生成预览，题目不落库**；用户编辑后走现有 `POST /questions`
- 聊天出题成功后，向该会话插一条助手消息摘要（「已为你生成一道题：《…》」），让后续聊天记得出过题；摘要消息同样记 `llm_call_id`。追问没有会话维度，不插摘要
- **聊天页出题**：人格 + `user_knowledge` 检索（≤3 条，按最近几条用户消息做全文检索）+ 最近 20 条对话；**不带 AI 画像与 `user_memory`**。检索失败降级为只带人格 + 对话
- **答题详情追问**：只带基础人格 + 题目 + 本次作答 + 四维 + gaps；**不带画像与记忆检索**
- 都走非流式 `complete()`，要求返回 JSON（题目预览结构），解析失败直接 502
- `llm_call_log`：`biz_type=GENERATE_QUESTION`；聊天出题 `biz_id=conversationId`，追问 `biz_id=answerId`

---

## 10. 调用记录

| 业务 | biz_type | biz_id | 备注 |
|---|---|---|---|
| 聊天回复 | `CHAT` | `conversationId` | assistant 消息回填 `llm_call_id` |
| 会话归档 | `ARCHIVE_CONVERSATION` | `archive.id` | 异步任务 |
| 聊天出题 | `GENERATE_QUESTION` | `conversationId` | |
| 追问出题 | `GENERATE_QUESTION` | `answerId` | |

- 请求前插 `status=0`，成功后更新 1、失败更新 2，与评估链路一致
- 聊天不做每日次数限流；归档不计入评估的每日 20 次

---

## 11. 用户 LLM 配置（BYOK，2026-11-30 反转原决策）

原方案是「部署者配一个 key，不做 BYOK」；现改为**每个用户填自己的 LLM 配置**。

- 表 `user_llm_config`：`user_id` 主键、`base_url`、`api_key_cipher`、`model`
- Key 用 AES-256-GCM 加密存储，密钥由 `CONFIG_SECRET` 派生（缺省回退 `JWT_SECRET`）；
  GET 只回掩码，日志不打印明文
- 接口：`GET/PUT/DELETE /settings/llm`，`POST /settings/llm/test`
- **不做部署者全局 fallback**：未配置时评估、聊天、出题、归档全部返回 400，引导去设置页
- 异步评估按 `answer.user_id` 取配置；聊天/出题/归档按当前登录用户取
- 每次调用把 `LlmConfig(baseUrl, apiKey, model)` 传给无状态的 `LlmClient`，不缓存、不跨用户复用
- Base URL 由用户填写，后端会向该地址发请求；自部署场景默认信任部署者邀请的账号，不额外做 SSRF 白名单
- **换 Base URL 必须重填 API Key**：否则账号 token 泄露后，攻击者可把地址改成自己的服务器、Key 留空，让后端把旧 Key 发过来
- embedding 也走 BYOK：用户自己在设置页填 embedding 的 Base URL / Key / 模型，与 LLM 配置同表不同列（2026-12-01 改）

---

## 12. 待定 / v2

- 用户记忆（`user_memory`）的 embedding 向量检索（画像匹配已在 v3 用上 embedding）
- 长会话滚动摘要（超过 20 轮后压缩旧消息）
- 聊天 token 用量提示
- 生成中的消息超时兜底
- 多实例：单流占位与 SSE 广播改用 Redis
- 画像「删了又写回」的规避（已删除内容黑名单）
