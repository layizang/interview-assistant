# AI 面试助手 · 接口文档 v1.3

> 第一阶段（纯 Java 后端 + 单点 AI 评估）。所有接口以此文档为准，实现时可讨论但不要偷偷改约定。
> v1.1（2026-11-17）：删除点赞接口与 `favoriteCount`；题目不再有参考答案字段；补齐每个接口的返回内容；补上登出接口。
> v1.3（2026-11-30）：新增用户 LLM 配置（BYOK），移除部署者全局 key；未配置的用户 AI 功能返回 400。

## 0. 全局约定

### 0.1 Base URL

```
http://localhost:8080/api/v1
```

### 0.2 统一返回体

所有接口（SSE 流式除外）返回：

```json
{ "code": 200, "message": "ok", "data": {} }
```

| code | 含义 |
|---|---|
| 200 | 成功 |
| 400 | 参数校验失败 |
| 401 | 未登录 / token 无效或过期 |
| 403 | 无权限（不是自己的资源） |
| 404 | 资源不存在 |
| 409 | 状态冲突（如已提交的作答被修改） |
| 429 | 请求过于频繁 |
| 500 | 服务内部错误 |
| 502 | 下游 AI 服务异常 |

- 成功但没有业务数据时 `data` 为 `null`（如登出、修改、删除）。
- 失败时 `data` 为 `null`，`message` 给用户可读文案。

### 0.3 ID 一律用字符串返回

数据库是 `BIGINT`，但 JSON 里**必须**返回字符串：

```json
{ "id": "1837492018374920192" }
```

原因：JS 的 Number 最大安全整数是 2^53-1，雪花 ID / 自增大 ID 会丢失精度。
入参也用字符串，后端自行转 `Long`（不合法返回 400）。

### 0.4 分页

请求：`page`（从 1 开始，默认 1）、`size`（默认 10，最大 50，超过按 50 处理）

响应：

```json
{ "list": [], "total": 128, "page": 1, "size": 10 }
```

- `total` 是满足条件的总条数，不是当前页条数
- `page` / `size` 回显后端实际使用的值（请求越界时会被纠正）

### 0.5 鉴权

除 `POST /auth/register`、`POST /auth/login` 外全部需要登录。

```
Authorization: Bearer <jwt>
```

JWT payload：`sub` = 用户 id，`jti` = 随机 UUID，`exp` = 过期时间。
**不在 JWT 里放用户名/角色**——用户信息可能变，token 里只放不可变且够用的 uid。
`jti` 与 Redis 白名单比对，实现单端登录：一个用户同时只有一张有效 token。

### 0.6 时间格式

`yyyy-MM-dd HH:mm:ss`，时区固定 `GMT+8`。

### 0.7 同名字段 `content` 的归属

`content` 在两个模块里含义不同，一律以所在模块的响应示例和字段表为准：

| 模块 | 来源 | 含义 |
|---|---|---|
| 题目 `/questions` | `question.content` | 题干 |
| 作答 `/answers` | `answer.content` | 用户作答原文 |
| 助手 `/assistant` | `message.content` | 聊天消息正文 |

- 作答模块的所有响应里，**题干正文不回传**，只给 `questionTitle`（= `question.title`），避免和作答 `content` 混淆。
- 作答模块的 `questionId` 指向 `question.id`，`id` 一律指 `answer.id`。

---

## 1. 认证模块 `/auth`

### 1.1 注册

`POST /auth/register`

```json
{ "username": "zhangsan", "password": "abc12345", "nickname": "张三" }
```

| 字段 | 规则 |
|---|---|
| username | 4~32 位，字母数字下划线，唯一 |
| password | 8~32 位，至少含字母和数字 |
| nickname | 可为空，默认取 username |

**响应**（`data` 是新用户 id 字符串）：

```json
{ "code": 200, "message": "ok", "data": "1" }
```

错误：400（格式不符）、409（用户名已存在）

### 1.2 登录

`POST /auth/login`

```json
{ "username": "zhangsan", "password": "abc12345" }
```

**响应**：

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "token": "eyJhbGciOiJIUzM4NCJ9...",
    "expireAt": "2026-11-24 10:00:00"
  }
}
```

| 字段 | 说明 |
|---|---|
| token | JWT，后续所有请求放在 `Authorization: Bearer` 里 |
| expireAt | token 过期时间，7 天后 |

错误：400、401（用户名或密码错误——**不要分开提示**，避免撞库探测）、403（账号被禁用）
登录失败顺序：先校验用户和密码，再看 `status`；顺序反了会暴露"账号存在但被禁用"。

### 1.3 登出

`POST /auth/logout`

需要 token。服务端删除 Redis 白名单中的 `login:{uid}`，旧 token 立即失效。

**响应**：

```json
{ "code": 200, "message": "ok", "data": null }
```

错误：401

### 1.4 当前用户

`GET /users/me`

**响应**：

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "id": "1",
    "username": "zhangsan",
    "nickname": "张三",
    "avatar": ""
  }
}
```

错误：401

---

## 2. 题目模块 `/questions`

### 2.1 题目列表

`GET /questions`

| 参数 | 说明 |
|---|---|
| page / size | 分页 |
| category | 可选，精确匹配：Java / MySQL / Redis / 算法 / 项目 |
| difficulty | 可选，1~3 |
| tagId | 可选，按标签过滤 |
| keyword | 可选，标题/题干模糊搜索 |
| favorited | 可选，`1` / `true` 时只返回我收藏的 |

**响应**：

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "list": [
      {
        "id": "10",
        "title": "synchronized 锁升级过程",
        "category": "Java",
        "difficulty": 2,
        "tags": [{ "id": "3", "name": "并发" }],
        "answerCount": 12,
        "favorited": true,
        "myAnswerStatus": "SUBMITTED",
        "createTime": "2026-11-14 10:00:00"
      }
    ],
    "total": 1,
    "page": 1,
    "size": 10
  }
}
```

| 字段 | 类型 | 说明 |
|---|---|---|
| id | string | 题目 id |
| title | string | 题目标题 |
| category | string | 分类 |
| difficulty | int | 1 易 / 2 中 / 3 难 |
| tags | array | `[{ id, name }]`，没有标签时为空数组 |
| answerCount | int | 该题被作答总次数（所有用户） |
| favorited | bool | 当前用户是否已收藏 |
| myAnswerStatus | string \| null | `DRAFT` / `SUBMITTED` / `EVALUATED` / `FAILED`，没作答为 `null`；取最近一次 |
| createTime | string | 创建时间 |

### 2.2 题目详情

`GET /questions/{id}`

**响应**（列表字段 + `content` + `source`）。这里的 `content` 是题干（`question.content`）：

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "id": "10",
    "title": "synchronized 锁升级过程",
    "content": "请描述 synchronized 的锁升级过程…",
    "category": "Java",
    "difficulty": 2,
    "source": "字节一面",
    "tags": [{ "id": "3", "name": "并发" }],
    "answerCount": 12,
    "favorited": false,
    "myAnswerStatus": null,
    "createTime": "2026-11-14 10:00:00"
  }
}
```

- **不返回任何答案类字段**。AI 参考答案只针对某一份作答生成，仅出现在评估结果里，作答前看不到。
- 错误：404（题目不存在或已下架）

### 2.3 新增题目

`POST /questions`

```json
{
  "title": "synchronized 锁升级过程",
  "content": "请描述…",
  "category": "Java",
  "difficulty": 2,
  "source": "字节一面",
  "tagNames": ["并发", "JUC"]
}
```

| 字段 | 必填 | 说明 |
|---|---|---|
| title | 是 | 最多 200 字 |
| content | 是 | 题干（`question.content`） |
| category | 否 | 默认空串 |
| difficulty | 否 | 默认 2 |
| source | 否 | 来源，默认空串 |
| tagNames | 否 | 标签名列表；后端负责"存在即复用、不存在则创建" |

**响应**（`data` 是新题目 id 字符串）：

```json
{ "code": 200, "message": "ok", "data": "12" }
```

错误：400、401

### 2.4 修改题目

`PUT /questions/{id}`

请求体同 2.3。`tagNames` 语义：

- `null`（不传）= 不修改标签
- `[]`（空数组）= 清空标签
- `["并发"]` = 全量替换为这些标签

**响应**：

```json
{ "code": 200, "message": "ok", "data": null }
```

错误：400、401、404

### 2.5 删除题目

`DELETE /questions/{id}`

逻辑删除（`deleted = 1`），不物理删除。

**响应**：

```json
{ "code": 200, "message": "ok", "data": null }
```

错误：401、404（不存在或已删除）

---

## 3. 标签模块

### 3.1 标签列表

`GET /tags`

**响应**：

```json
{
  "code": 200,
  "message": "ok",
  "data": [
    { "id": "3", "name": "并发", "useCount": 12 },
    { "id": "7", "name": "JVM", "useCount": 8 }
  ]
}
```

- 按 `useCount` 降序，最多返回 50 个
- `useCount` 是该标签被多少道题引用
- 没有标签时 `data` 为空数组 `[]`

错误：401

---

## 4. 作答模块 `/answers`

> 状态机：`DRAFT → SUBMITTED → EVALUATED`，以及 `FAILED`（评估失败，可重试）
> **一旦 SUBMITTED，内容不可再改**（409）。
> 同一题允许多次作答，每次都产生新的 `id`。
> **字段归属：本模块的 `content` 一律指 `answer.content`（用户作答原文）；题干正文不回传，只给 `questionTitle`（`question.title`）；`questionId` 指向 `question.id`，`id` 一律指 `answer.id`。**

### 4.1 创建草稿

`POST /answers`

```json
{ "questionId": "10", "content": "synchronized 是…" }
```

| 字段 | 必填 | 说明 |
|---|---|---|
| questionId | 是 | 指向 `question.id` |
| content | 是 | 用户作答原文（`answer.content`） |

约束：同一用户对同一题目**只允许存在一份 DRAFT**，重复创建返回已有的那份（幂等）。

**响应**：

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "id": "5",
    "questionId": "10",
    "content": "synchronized 是…",
    "status": "DRAFT"
  }
}
```

错误：400、401、404（题目不存在）

### 4.2 修改草稿

`PUT /answers/{id}`

```json
{ "content": "修改后的内容…" }
```

`content` = 用户作答原文（`answer.content`），修改时只接受这一个字段，`questionId` 不可改。

仅 `DRAFT` 状态可改，否则 409。

**响应**：

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "id": "5",
    "questionId": "10",
    "content": "修改后的内容…",
    "status": "DRAFT"
  }
}
```

错误：400、401、403（不是自己的作答）、404、409（已提交不可改）

### 4.3 提交（触发 AI 评估）

`POST /answers/{id}/submit`

- 校验：字数 ≥ 20（低于此值直接 400，别浪费 token）
- 动作：`status=DRAFT → SUBMITTED`，写 `submitTime`，题目 `answerCount+1`，投递评估任务
- 响应字段：`id` = `answer.id`，`status` = `answer.status`，`submitTime` = `answer.submit_time`（首次提交时间，重复提交不覆盖）

**响应**：

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "id": "5",
    "status": "SUBMITTED",
    "submitTime": "2026-11-14 10:05:00"
  }
}
```

- **幂等**：重复提交直接返回当前状态和首次提交时间，不重复投递
- 错误：400（字数不足）、401、403、404

### 4.4 我的作答列表

`GET /answers/mine?questionId=&page=&size=`

`questionId` 可选，传了只看这道题的作答。按提交时间倒序。

**响应**：

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "list": [
      {
        "id": "5",
        "questionId": "10",
        "questionTitle": "synchronized 锁升级过程",
        "status": "EVALUATED",
        "wordCount": 320,
        "submitTime": "2026-11-14 10:05:00",
        "avgScore": 3.25,
        "depthLevel": 2
      }
    ],
    "total": 1,
    "page": 1,
    "size": 10
  }
}
```

| 字段 | 来源 | 说明 |
|---|---|---|
| id | `answer.id` | 作答 id |
| questionId | `answer.question_id` → `question.id` | 题目 id |
| questionTitle | `question.title` | 题目标题，**不是题干正文** |
| status | `answer.status` | 数字 0~3 转成字符串返回 |
| wordCount | `answer.word_count` | 字符数 |
| submitTime | `answer.submit_time` | 未提交的草稿为 `null` |
| avgScore | `answer_evaluation` 四维均值 | 未出评时为 `null` |
| depthLevel | `answer_evaluation.depth_level` | 未出评时为 `null` |

错误：401

### 4.5 作答详情（含评估）

`GET /answers/{id}`

**响应**：

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "id": "5",
    "questionId": "10",
    "questionTitle": "synchronized 锁升级过程",
    "content": "用户作答原文（answer.content）…",
    "status": "EVALUATED",
    "submitTime": "2026-11-14 10:05:00",
    "evaluation": {
      "aiAnswer": "AI 针对本次作答给出的参考回答…",
      "dimensions": [
        { "key": "tech",       "name": "技术点覆盖", "level": 4, "comment": "覆盖了锁升级的主干" },
        { "key": "logic",      "name": "逻辑顺序",   "level": 3, "comment": "偏序清晰，缺收尾" },
        { "key": "depth",      "name": "深度",       "level": 2, "comment": "没讲偏向锁废弃" },
        { "key": "expression", "name": "表达",       "level": 4, "comment": "简洁" }
      ],
      "gaps": ["未提及偏向锁已废弃", "未说明锁升级不可逆"],
      "nextAction": "下次答锁相关题先给时间线，再补底层原因",
      "promptVersion": "v1",
      "createTime": "2026-11-14 10:06:20"
    }
  }
}
```

| 字段 | 来源 | 说明 |
|---|---|---|
| id | `answer.id` | 作答 id |
| questionId | `answer.question_id` → `question.id` | 题目 id |
| questionTitle | `question.title` | 题目标题，**题干正文不回传** |
| content | `answer.content` | 用户作答原文，**不是题干** |
| status | `answer.status` | 数字 0~3 转成字符串返回 |
| submitTime | `answer.submit_time` | 草稿为 `null` |
| evaluation | `answer_evaluation` + `answer.ai_answer` | `status != EVALUATED` 时为 `null` |
| evaluation.aiAnswer | `answer.ai_answer` | AI 针对**本次作答**生成的参考回答（不是题目级预置答案） |
| evaluation.dimensions | `answer_evaluation` 四列 | 固定 4 项，`key` 固定为 tech / logic / depth / expression，`level` 1~5 |
| evaluation.gaps | `answer_evaluation.gaps` | 具体缺失点数组 |
| evaluation.nextAction | `answer_evaluation.next_action` | 下一步改进动作 |
| evaluation.promptVersion | `answer_evaluation.prompt_version` | 产出这份结果的 prompt 版本 |
| evaluation.createTime | `answer_evaluation.create_time` | 评估时间 |

错误：401、403（查看他人作答）、404

### 4.6 评估结果（轮询）

`GET /answers/{id}/evaluation`

**响应**（未完成时 `evaluation` 为 `null`，`status` 在顶层）：

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "status": "SUBMITTED",
    "evaluation": null
  }
}
```

完成时：

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "status": "EVALUATED",
    "evaluation": {
      "aiAnswer": "…",
      "dimensions": [
        { "key": "tech", "name": "技术点覆盖", "level": 4, "comment": "…" },
        { "key": "logic", "name": "逻辑顺序", "level": 3, "comment": "…" },
        { "key": "depth", "name": "深度", "level": 2, "comment": "…" },
        { "key": "expression", "name": "表达", "level": 4, "comment": "…" }
      ],
      "gaps": ["…"],
      "nextAction": "…",
      "promptVersion": "v1",
      "createTime": "2026-11-14 10:06:20"
    }
  }
}
```

错误：401、403、404

### 4.7 评估结果（SSE 流式）

`GET /answers/{id}/evaluation/stream`（`Accept: text/event-stream`）

**不套统一返回体**，直接推送事件：

```
event: meta
data: {"status":"SUBMITTED"}

event: chunk
data: {"text":"先说结论——synchronized 的锁"}

event: chunk
data: {"text":"升级是单向的…"}

event: done
data: {"dimensions":[...],"gaps":[...],"nextAction":"…"}

event: error
data: {"message":"AI 服务超时"}
```

| 事件 | data 内容 |
|---|---|
| meta | `{ status }`，建立连接后立即推送 |
| chunk | `{ text }`，增量文本，前端按序拼接 |
| done | 完整评估对象，字段同 4.5 的 `evaluation` |
| error | `{ message }`，之后连接关闭，`answer.status = FAILED` |

- 前端先展示 `chunk` 拼接的流式文本，`done` 到达后再渲染四维度卡片
- **同一份作答同时只允许一个生成中的流**；重复发起时在流内返回 `error` 事件（`message` 为「该作答已有正在进行的流」），不使用 HTTP 429——SSE 端点的错误统一走事件，避免内容协商冲突
- 错误：401、403、404（建立连接前）；建立后的错误（重复流、模型失败）统一通过 `error` 事件返回

### 4.8 重新评估

`POST /answers/{id}/evaluate`

仅 `FAILED` 或 `EVALUATED` 可调用。状态重置为 `SUBMITTED` 并重新投递评估任务。

**响应**：

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "id": "5",
    "status": "SUBMITTED"
  }
}
```

- 响应字段：`id` = `answer.id`，`status` = `answer.status`
- 限流：每人每天 20 次（429）
- 错误：401、403、404、409（DRAFT / SUBMITTED 状态不可重新评估）、429

### 4.9 追问出题

`POST /answers/{id}/follow-up`

基于已评估作答生成一道追问题目，返回题目预览（不落库）。详见 7.9。

---

## 5. 收藏模块

### 5.1 收藏 / 取消收藏

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/questions/{id}/favorite` | 收藏（幂等） |
| DELETE | `/questions/{id}/favorite` | 取消收藏（幂等） |

**收藏响应**：

```json
{ "code": 200, "message": "ok", "data": { "favorited": true } }
```

**取消收藏响应**：

```json
{ "code": 200, "message": "ok", "data": { "favorited": false } }
```

- 重复收藏 / 重复取消都返回成功，不会报错也不会产生重复记录
- `favorited` 是当前用户对该题的状态
- 错误：401、404（题目不存在）

---

## 6. 统计模块 `/stats`

### 6.1 我的统计

`GET /stats/me?days=30`

`days` 默认 30，表示统计最近多少天。

**响应**：

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "answerCount": 42,
    "evaluatedCount": 38,
    "avgScores": {
      "tech": 3.4,
      "logic": 3.1,
      "depth": 2.2,
      "expression": 3.6
    },
    "weakestDimension": "depth",
    "streakDays": 5,
    "dailyCounts": [
      { "date": "2026-11-12", "count": 2 },
      { "date": "2026-11-14", "count": 3 }
    ]
  }
}
```

| 字段 | 说明 |
|---|---|
| answerCount | 统计区间内提交的作答数 |
| evaluatedCount | 其中已出评的数量 |
| avgScores | 四维均分；某维度没有数据时为 `0` |
| weakestDimension | 均分最低的维度 key；没有已出评作答时为 `null` |
| streakDays | 连续作答天数（截至今天） |
| dailyCounts | 按日期升序，只含有作答的日期；`date` 格式 `yyyy-MM-dd` |

这是错题归因的出口——`weakestDimension` 直接回答"我该补哪块"。

错误：401

---

## 7. AI 助手模块 `/assistant`

### 7.0 模块约定

- 全部接口需要登录；只能访问自己的会话与配置，越权返回 403。
- **记忆按用户共享，不按会话隔离**：会话只是对话容器，检索和画像始终以 `user_id` 为维度。
- 本模块的 `content` 指消息正文（见 0.7）；例外是 7.8、7.9 的题目预览，`content` 为题干。
- 会话与消息用**物理删除**（题库/作答是逻辑删除）：删除会话时，消息与归档批次头在同一事务内删除；`user_memory`（记忆条目）与 `user_impression`（画像）保留。
- **归档是异步的**：接口立即返回，后台生成；会话列表的 `archiveStatus` 取该会话最近一次归档批次状态，取值为 `NONE` / `PROCESSING` / `SUCCESS` / `FAILED`。
- 记忆条目（`user_memory`）对用户不可见，用户只能管理画像条目（见 7.11~7.13）。
- 上下文拼装、检索规则见 `docs/assistant-design.md`。

### 7.1 会话列表

`GET /assistant/conversations?page=1&size=20`

**响应**：

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "list": [
      {
        "id": "12",
        "title": "锁升级没讲透",
        "lastMessageTime": "2026-11-24 21:30:00",
        "archiveStatus": "SUCCESS"
      }
    ],
    "total": 1,
    "page": 1,
    "size": 20
  }
}
```

- 按 `last_message_time` 倒序，没有消息的会话（`null`）排最后
- 分页规则同 0.4，`size` 默认 20
- `archiveStatus`：取该会话最近一次归档批次的状态，从未归档为 `NONE`；前端据此给归档按钮着色，`FAILED` 标红

### 7.2 新建会话

`POST /assistant/conversations`

无请求体。

```json
{ "code": 200, "message": "ok", "data": { "id": "13", "title": "新对话", "lastMessageTime": null } }
```

- 标题初始为「新对话」，第一条用户消息发送后自动改为该消息前 20 字

### 7.3 删除会话

`DELETE /assistant/conversations/{id}`

- 成功 `data` 为 `null`；会话下的消息一并物理删除
- 错误：401、403、404

### 7.4 消息列表

`GET /assistant/conversations/{id}/messages?page=1&size=30`

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "list": [
      { "id": "98", "role": "assistant", "content": "从你最近 12 次评估看…", "createTime": "2026-11-24 21:31:12" },
      { "id": "97", "role": "user", "content": "我最近哪块最弱？", "createTime": "2026-11-24 21:31:00" }
    ],
    "total": 2,
    "page": 1,
    "size": 30
  }
}
```

- `role`：`user` / `assistant`
- **按 id 倒序**（page=1 是最新一页），前端展示前自行反转
- `size` 默认 30，最大 50
- 错误：401、403、404

### 7.5 发送消息（SSE 流式）

`POST /assistant/conversations/{id}/messages/stream`（`Accept: text/event-stream, application/json`）

```json
{ "content": "我最近哪块最弱？" }
```

- `content` 去空格后 1~2000 字，超出 400
- 请求体是 JSON（`Content-Type: application/json`），响应不套统一返回体，直接推事件：

```
event: meta
data: {"conversationId":"12","userMessageId":"97"}

event: chunk
data: {"text":"从你最近 12 次评估看…"}

event: done
data: {"assistantMessageId":"98","content":"从你最近 12 次评估看…"}

event: error
data: {"message":"AI 服务超时"}
```

| 事件 | data |
|---|---|
| meta | `{ conversationId, userMessageId }`，连接建立后立即推送 |
| chunk | `{ text }`，增量正文，前端按序拼接 |
| done | `{ assistantMessageId, content }`，完整回复已落库 |
| error | `{ message }`，之后关闭连接；用户消息保留，助手消息不落库 |

- 用户消息在开始生成前落库；首条用户消息同时把会话标题改为其前 20 字。助手消息在生成成功后落库，并在同一事务内更新 `last_message_time`
- **同一会话同时只允许一个生成中的流**：重复请求在建流前返回 409
- 建立连接前的错误按项目统一约定返回 **HTTP 200 + JSON 业务码**（400/401/403/404/409）。请求头必须同时接受 `application/json`（`Accept: text/event-stream, application/json`），否则异常响应会因内容协商失败变成 500 空响应。建立连接后的错误（模型失败、超时）走 `error` 事件
- 客户端断开不中断生成，生成完成后照常落库
- 输入上下文（每次请求现场查，不缓存）：人格配置（`user_ai_profile`）+ AI 画像（收藏的最多 20 条必带 + 未收藏的随机 5 条）+ `user_memory` 检索（STUDY 3 / PERSONAL 1 / CHAT 1，出现近况词时 CHAT 2）+ 最近 10 轮对话；**不检索 `user_knowledge`**。画像/记忆检索失败时降级为「人格 + 最近对话」，聊天不失败
- 条数上限在 `application.yml` 的 `assistant.impression.*` 配置

### 7.6 读取人格配置

`GET /assistant/profile`

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "callMe": "",
    "background": "",
    "toneExtra": "",
    "personaExtra": ""
  }
}
```

- 从未配置过时返回四项空串

### 7.7 保存人格配置

`PUT /assistant/profile`

```json
{
  "callMe": "小陈",
  "background": "一名想做 Java 后端开发的大学生",
  "toneExtra": "多用反问",
  "personaExtra": "像有几年经验的同事"
}
```

| 字段 | 约束 |
|---|---|
| callMe | ≤32 字 |
| background | ≤300 字 |
| toneExtra | ≤200 字 |
| personaExtra | ≤300 字 |

- 四项合计 ≤500 字，超出 400
- 全量覆盖；未传的字段按空串处理；四项全空即「无自定义人格」，助手自然发挥
- 人格只影响助手回复的语气与称呼，不影响评估评分、gaps 与统计
- **人格自述优先于 AI 画像**：两者冲突时以人格为准
- 响应同 7.6

### 7.8 基于会话出题

`POST /assistant/questions/generate`

```json
{ "conversationId": "12" }
```

**响应**（题目预览，题目本身不落库）：

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "title": "偏向锁为什么被废弃？",
    "content": "JDK 15 起偏向锁默认关闭…",
    "category": "Java",
    "difficulty": 2,
    "tagNames": ["并发", "JVM"],
    "source": "AI生成"
  }
}
```

- 题目本身**不落库**；用户确认后前端调 `POST /questions` 入库（见 2.3）
- 生成成功后，在该会话插入一条助手消息摘要，如「已为你生成一道题：《偏向锁为什么被废弃？》」，使后续聊天记得出过题；刷新消息列表可见
- 输入：最近 20 条对话 + 人格 + `user_knowledge` 检索（最多 3 条，按最近几条用户消息做全文检索）；**不带 AI 画像与 `user_memory`**。检索失败降级为只带人格 + 对话
- 调用记录写 `llm_call_log`：`biz_type=GENERATE_QUESTION`、`biz_id=conversationId`
- 错误：401、403、404（会话不存在或不属于当前用户）、502（模型失败）

### 7.9 基于作答追问出题

`POST /answers/{id}/follow-up`

无请求体。接口挂在作答模块（`AnswerController`），说明集中写在此处，入口见 4.9。

**响应**：同 7.8 的题目预览，`source` 为 `AI追问`。

- 仅 `EVALUATED` 的作答可调用，其他状态 409
- 输入：题目、本次作答、评估四维、`gaps`、`nextAction`（下一步改进）与基础人格配置；**不带 AI 画像与记忆检索**
- 题目本身**不落库**；用户确认后前端调 `POST /questions` 入库（见 2.3）
- 没有会话维度：不插聊天摘要，不改 `last_message_time`，不影响归档
- `llm_call_log.biz_type=GENERATE_QUESTION`、`biz_id=answerId`
- 错误：401、403、404（作答不存在）、409（非 EVALUATED）、502（模型失败或返回非 JSON）

### 7.10 归档会话

`POST /assistant/conversations/{id}/archive`

无请求体。

```json
{ "code": 200, "message": "ok", "data": { "archiveId": "8", "status": "PROCESSING" } }
```

- **异步**：接口立即返回，后台把**归档水位之后的新消息**交给模型分类总结，写入 `user_memory` 与 `user_impression`，成功后推进 `conversation.last_archived_message_id`
- 只处理新消息；从未归档时从会话第一条消息开始
- 没有新消息或没有值得归档的内容：400「没有可归档的新内容」，不调模型、不建批次
- 同一会话已有 `PROCESSING` 批次：409
- 失败整体回滚（不写记忆、不写画像、不推水位），批次 `status=FAILED`；前端从 7.1 的 `archiveStatus` 感知，按钮标红，可重新归档
- 停在 `PROCESSING` 超过 `assistant.archive.watchdog.stale-minutes`（默认 10 分钟）的批次由看门狗标记失败，并释放会话归档锁
- 画像输出 `{trait, content}`：先按 `trait` 归一化精确匹配，再按 embedding 余弦相似度（`assistant.impression.embedding-threshold`，默认 0.85）；embedding 未配置或调用失败时退回字符 bigram（`assistant.impression.bigram-threshold`，默认 0.6）
- 命中就 `hit_count + 1`，达到 `assistant.impression.confirm-count`（默认 3）才 `confirmed=1` 生效；未达门槛是候选，对用户完全隐藏，不进列表、不进聊天上下文、不可收藏
- 一次最多 2 条；少于 3 轮（6 条消息）的批次不产画像；一批内同一 trait 只计一次
- embedding 是可选项（`embedding.*`，OpenAI 兼容 `/embeddings`），不配置不影响归档
- 归档不计入每日评估限流
- 错误：400、401、403、404、409

### 7.11 画像列表

`GET /assistant/impressions`

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "list": [
      {
        "id": "3",
        "content": "他遇到问题会先自己查资料，再开口问。",
        "favorited": false,
        "createTime": "2026-11-26 15:20:00"
      }
    ]
  }
}
```

- 只返回已印证（`confirmed=1`）的画像；未达印证次数的是隐藏候选，不在此接口出现
- 按 id 倒序；未生成过返回空数组
- `favorited`：用户是否收藏。**收藏的画像每次聊天必带**，最多 `assistant.impression.favorite-max` 条（默认 20，按收藏时间倒序）；未收藏的每次随机带 `assistant.impression.random-count` 条（默认 5）
- 条目只读，用户不能编辑；可收藏/取消收藏、单条删除或清空全部

### 7.12 删除单条画像

`DELETE /assistant/impressions/{id}`

- 成功 `data` 为 `null`；物理删除
- 隐藏候选按不存在处理，返回 404
- 删除后 AI 下次归档可能重新写回同一条（已知行为）
- 错误：401、403、404

### 7.13 清空画像

`DELETE /assistant/impressions`

```json
{ "code": 200, "message": "ok", "data": { "deleted": 5 } }
```

- 物理删除当前用户全部画像条目（含收藏与未生效候选）；`deleted` 为删除条数（int）
- 错误：401

### 7.14 收藏画像

`PUT /assistant/impressions/{id}/favorite`

```json
{ "code": 200, "message": "ok", "data": { "favorited": true } }
```

- 幂等：已收藏时直接返回成功，**不刷新收藏时间**
- 收藏只影响聊天上下文携带，不改变画像内容
- 错误：401、403、404

### 7.15 取消收藏画像

`DELETE /assistant/impressions/{id}/favorite`

```json
{ "code": 200, "message": "ok", "data": { "favorited": false } }
```

- 幂等：未收藏时也返回成功
- 错误：401、403、404

---

## 8. 用户 LLM 配置 `/settings/llm`

每个账号使用自己的 OpenAI 兼容服务（Base URL / API Key / 模型）。Key 提交后 AES-GCM 加密存库，
接口只回显掩码，任何日志都不打印明文。

**未配置时，所有 AI 功能返回 400**：4.3 提交评估、4.8 重新评估、7.5 聊天、7.8 出题、7.9 追问、7.10 归档。
部署者不再提供全局 `LLM_API_KEY`。

### 8.1 读取配置

`GET /settings/llm`

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "configured": true,
    "baseUrl": "https://api.deepseek.com",
    "model": "deepseek-flash",
    "apiKeyMasked": "sk-****abcd"
  }
}
```

- 未配置时 `configured=false`，其余字段为空串
- `apiKeyMasked` 只显示前 3 位和后 4 位；解密失败时返回「****（无法解密，请重新填写）」

### 8.2 保存配置

`PUT /settings/llm`

```json
{ "baseUrl": "https://api.deepseek.com", "apiKey": "sk-...", "model": "deepseek-flash" }
```

| 字段 | 约束 |
|---|---|
| baseUrl | 必填，`http://` 或 `https://` 开头，≤255 字，末尾 `/` 自动去掉 |
| model | 必填，≤100 字 |
| apiKey | 首次必填；已有配置时留空表示不修改；≤512 字 |

- 响应同 8.1
- **更换 Base URL 时必须同时填写 API Key**（防止账号 token 泄露后，把已保存的 Key 转发到攻击者控制的地址）
- Key 用 `CONFIG_SECRET`（缺省回退 `JWT_SECRET`）派生的 AES-256-GCM 密钥加密；更换密钥后需要重新填写

### 8.3 清除配置

`DELETE /settings/llm`

- 成功 `data` 为 `null`；清除后所有 AI 功能立即返回 400

### 8.4 测试连接

`POST /settings/llm/test`

请求体可选，字段同 8.2；`apiKey` 留空且有已保存的 Key 时使用已保存的。

- 会真实调用一次模型（`max_tokens=8`），产生少量费用
- `apiKey` 留空时只能测试已保存的 Base URL；换地址必须重填 Key
- 成功 `data` 为 `null`；key/端点/模型不可用时返回 502

### 8.5 Embedding 配置 `/settings/embedding`（可选）

画像 v3 的相似度匹配用。**未配置不是错误**：归档、聊天、出题正常，
画像匹配退回 `trait` 精确 + 字符 bigram。Key 加密与防护规则同 8.2。

- `GET /settings/embedding`：响应同 8.1
- `PUT /settings/embedding`：请求体同 8.2；只写 embedding 三列，不影响 LLM 配置
- `DELETE /settings/embedding`：只清空 embedding 三列，LLM 配置保留
- `POST /settings/embedding/test`：真实调用一次 `/embeddings`，成功 `data=null`，失败 502
- 更换 Base URL 必须同时填写 API Key

---

## 9. 错误码细节

| code | 典型场景 |
|---|---|
| 400 | 参数缺失/格式错/作答少于 20 字 |
| 401 | 未带 token、token 无效或过期 |
| 403 | 访问别人的作答、账号被禁用 |
| 404 | 题目/作答不存在或已删除 |
| 409 | 已提交的作答被修改、重复创建草稿冲突、会话已有生成中的流、非 EVALUATED 作答追问 |
| 429 | AI 评估限流 |
| 502 | 下游模型超时/返回非 JSON |

> 说明：账号被禁用返回 403（不是 401），但登录接口内部先验密码再看状态，避免无密码枚举。

---

## 10. 实现顺序建议

1. 全局：统一返回体、异常处理器、JWT 拦截器、`Long→String` 序列化
2. 认证（register / login / logout / me）
3. 题目 + 标签（列表、详情、新增、修改、删除、标签列表）
4. 作答（草稿 → 提交，先不接 AI，提交后直接置 `SUBMITTED`）
5. 收藏（先落 MySQL，W5 再上 Redis）
6. AI 评估（W7，含 SSE）
7. 统计（W6）
8. AI 助手（第二阶段）：会话/消息 CRUD → 流式聊天 → 人格配置 → 知识片段与检索 → AI 出题/追问
