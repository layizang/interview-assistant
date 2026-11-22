# AI 面试助手 · 接口文档 v1.1

> 第一阶段（纯 Java 后端 + 单点 AI 评估）。所有接口以此文档为准，实现时可讨论但不要偷偷改约定。
> v1.1（2026-11-17）：删除点赞接口与 `favoriteCount`；题目不再有参考答案字段；补齐每个接口的返回内容；补上登出接口。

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

## 7. 错误码细节

| code | 典型场景 |
|---|---|
| 400 | 参数缺失/格式错/作答少于 20 字 |
| 401 | 未带 token、token 无效或过期 |
| 403 | 访问别人的作答、账号被禁用 |
| 404 | 题目/作答不存在或已删除 |
| 409 | 已提交的作答被修改、重复创建草稿冲突 |
| 429 | AI 评估限流、SSE 并发流冲突 |
| 502 | 下游模型超时/返回非 JSON |

> 说明：账号被禁用返回 403（不是 401），但登录接口内部先验密码再看状态，避免无密码枚举。

---

## 8. 实现顺序建议

1. 全局：统一返回体、异常处理器、JWT 拦截器、`Long→String` 序列化
2. 认证（register / login / logout / me）
3. 题目 + 标签（列表、详情、新增、修改、删除、标签列表）
4. 作答（草稿 → 提交，先不接 AI，提交后直接置 `SUBMITTED`）
5. 收藏（先落 MySQL，W5 再上 Redis）
6. AI 评估（W7，含 SSE）
7. 统计（W6）
