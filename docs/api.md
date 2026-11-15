# AI 面试助手 · 接口文档 v1.0

> 第一阶段（纯 Java 后端 + 单点 AI 评估）。所有接口以此文档为准，实现时可讨论但不要偷偷改约定。

## 0. 全局约定

### 0.1 Base URL

```
http://localhost:8080/api/v1
```

### 0.2 统一返回体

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

失败时 `data` 为 `null`，`message` 给用户可读文案。

### 0.3 ID 一律用字符串返回

数据库是 `BIGINT`，但 JSON 里**必须**返回字符串：

```json
{ "id": "1837492018374920192" }
```

原因：JS 的 Number 最大安全整数是 2^53-1，雪花 ID / 自增大 ID 会丢失精度。
入参也用字符串，后端自行转 `Long`（不合法返回 400）。

### 0.4 分页

请求：`page`（从 1 开始，默认 1）、`size`（默认 10，最大 50）

响应：

```json
{ "list": [], "total": 128, "page": 1, "size": 10 }
```

### 0.5 鉴权

除 `POST /auth/register`、`POST /auth/login` 外全部需要登录。

```
Authorization: Bearer <jwt>
```

JWT payload：`{ "uid": "123", "exp": 1700000000 }`，有效期 7 天。
**不在 JWT 里放用户名/角色**——用户信息可能变，token 里只放不可变且够用的 `uid`。

### 0.6 时间格式

`yyyy-MM-dd HH:mm:ss`，时区固定 `GMT+8`。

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

```json
{ "code": 200, "message": "ok", "data": { "id": "1" } }
```

错误：400（格式不符）、409（用户名已存在）

### 1.2 登录

`POST /auth/login`

```json
{ "username": "zhangsan", "password": "abc12345" }
```

```json
{
  "code": 200,
  "message": "ok",
  "data": { "token": "eyJhbGci...", "expireAt": "2026-11-21 10:00:00" }
}
```

错误：400、401（用户名或密码错误——**不要分开提示**，避免撞库探测）

### 1.3 当前用户

`GET /users/me` → `{ "id": "1", "username": "zhangsan", "nickname": "张三", "avatar": "" }`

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
| keyword | 可选，标题/正文模糊搜索 |
| favorited | 可选，`1` 时只返回我收藏的 |

```json
{
  "code": 200,
  "message": "ok",
  "data": {
    "list": [{
      "id": "10",
      "title": "synchronized 锁升级过程",
      "category": "Java",
      "difficulty": 2,
      "tags": [{ "id": "3", "name": "并发" }],
      "answerCount": 12,
      "favorited": true,
      "myAnswerStatus": "SUBMITTED",
      "createTime": "2026-11-14 10:00:00"
    }],
    "total": 1, "page": 1, "size": 10
  }
}
```

> `myAnswerStatus` 取该用户在此题上**最新一次**作答的状态，没有则 `null`。
> `favorited` 未登录时恒为 false。

### 2.2 题目详情

`GET /questions/{id}`

在列表字段基础上多返回 `content`。**注意：不返回 `referenceAnswer`**——
泄题会让"盲评"失效。参考答案只在评估结果里出现。

### 2.3 新增题目

`POST /questions`

```json
{ "title": "…", "content": "…", "category": "Java", "difficulty": 2,
  "source": "字节一面", "tagNames": ["并发", "JUC"] }
```

`tagNames` 传名字，后端负责"存在即复用、不存在则创建"。

### 2.4 修改 / 2.5 删除

`PUT /questions/{id}`、`DELETE /questions/{id}`（逻辑删除）

---

## 3. 标签模块

`GET /tags` → `[ { "id": "3", "name": "并发", "useCount": 12 } ]`

按 `useCount` 降序，最多返回 50 个。

---

## 4. 作答模块 `/answers`

> 状态机：`DRAFT → SUBMITTED → EVALUATED`，以及 `FAILED`（评估失败，可重试）
> **一旦 SUBMITTED，内容不可再改**（409）。

### 4.1 创建草稿

`POST /answers`

```json
{ "questionId": "10", "content": "synchronized 是…" }
```

约束：同一用户对同一题目**只允许存在一份 DRAFT**，重复创建返回已有的那份（幂等）。

```json
{ "code": 200, "message": "ok",
  "data": { "id": "5", "questionId": "10", "content": "…", "status": "DRAFT" } }
```

### 4.2 修改草稿

`PUT /answers/{id}` → `{ "content": "…" }`
仅 `DRAFT` 状态可改，否则 409。

### 4.3 提交（触发 AI 评估）

`POST /answers/{id}/submit`

- 校验：字数 ≥ 20（低于此值直接 400，别浪费 token）
- 动作：`status=DRAFT → SUBMITTED`，写 `submitTime`，题目 `answerCount+1`，投递评估任务
- 返回 `{ "id": "5", "status": "SUBMITTED" }`

**幂等**：重复提交直接返回当前状态，不重复投递。

### 4.4 我的作答列表

`GET /answers/mine?questionId=&page=&size=`

```json
{ "id": "5", "questionId": "10", "questionTitle": "…",
  "status": "EVALUATED", "wordCount": 320, "submitTime": "…",
  "avgScore": 3.25, "depthLevel": 2 }
```

### 4.5 作答详情（含评估）

`GET /answers/{id}`

```json
{
  "id": "5",
  "questionId": "10",
  "questionTitle": "synchronized 锁升级过程",
  "content": "用户作答原文…",
  "status": "EVALUATED",
  "submitTime": "2026-11-14 10:05:00",
  "evaluation": {
    "aiAnswer": "AI 的参考答案…",
    "dimensions": [
      { "key": "tech",       "name": "技术点覆盖", "level": 4, "comment": "…" },
      { "key": "logic",      "name": "逻辑顺序",   "level": 3, "comment": "…" },
      { "key": "depth",      "name": "深度",       "level": 2, "comment": "…" },
      { "key": "expression", "name": "表达",       "level": 4, "comment": "…" }
    ],
    "gaps": ["未提及偏向锁已废弃", "未说明锁升级不可逆"],
    "nextAction": "下次答锁相关题先给时间线，再补底层原因",
    "promptVersion": "v1",
    "createTime": "2026-11-14 10:06:20"
  }
}
```

- `status != EVALUATED` 时 `evaluation` 为 `null`
- 查看他人作答：403（第一阶段不做社区，只允许看自己）

### 4.6 评估结果（轮询）

`GET /answers/{id}/evaluation`

返回 4.5 里的 `evaluation` 对象；未完成时 `data=null`，`status` 单独放在顶层：

```json
{ "code": 200, "message": "ok", "data": { "status": "SUBMITTED", "evaluation": null } }
```

### 4.7 评估结果（SSE 流式）

`GET /answers/{id}/evaluation/stream`（`Accept: text/event-stream`）

事件格式：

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

- 前端先展示 `chunk` 拼接的流式文本，`done` 到达后再渲染四维度卡片
- `error` 之后连接关闭，`answer.status=FAILED`
- **同一份作答同时只允许一个生成中的流**；重复发起返回 429

### 4.8 重新评估

`POST /answers/{id}/evaluate`

仅 `FAILED` 或 `EVALUATED` 可调用；限流：每人每天 20 次（429）。

---

## 5. 收藏模块

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/questions/{id}/favorite` | 收藏（幂等） |
| DELETE | `/questions/{id}/favorite` | 取消收藏（幂等） |
| POST | `/questions/{id}/like` | 点赞（幂等） |
| DELETE | `/questions/{id}/like` | 取消点赞 |

全部返回 `{ "favorited": true, "favoriteCount": 21 }` 这类实时状态。

---

## 6. 社区模块 `/posts`

> 分享的是「题目 + AI 分析」，不是单纯的作答原文。
> **默认不公开作答原文**（`shareMyAnswer` 默认 false），公开是选项不是默认。

### 6.1 分享一次作答

`POST /posts`

```json
{ "answerId": "5", "title": "synchronized 锁升级，我漏了这两点", "shareMyAnswer": false }
```

| 字段 | 规则 |
|---|---|
| answerId | 必填，只能是自己的作答 |
| title | 可选，最长 200，默认取题目标题 |
| shareMyAnswer | 是否公开作答原文，默认 false |

```json
{ "code": 200, "message": "ok", "data": { "id": "12", "createTime": "2026-11-14 16:00:00" } }
```

- **幂等**：同一 `answerId` 重复分享返回同一篇（刷新快照，不新建）
- 409：作答尚未出评（没分析可分享）
- 403：不是自己的作答

### 6.2 取消分享

`DELETE /posts/{id}` → 逻辑删除。之后再分享同一作答，会恢复原记录。

### 6.3 社区列表

`GET /posts?page=1&size=10&sort=latest|hot`

```json
{
  "code": 200, "message": "ok",
  "data": {
    "list": [{
      "id": "12",
      "title": "synchronized 锁升级，我漏了这两点",
      "excerpt": "四维度里深度只有 2 分，主要卡在……",
      "authorId": "1", "authorName": "张三",
      "questionId": "10", "questionTitle": "synchronized 锁升级过程",
      "likeCount": 8, "commentCount": 3, "liked": false,
      "mine": false,
      "createTime": "2026-11-14 16:00:00"
    }],
    "total": 1, "page": 1, "size": 10
  }
}
```

`sort=hot` 按 `like_count + comment_count` 倒序。

### 6.4 帖子详情

`GET /posts/{id}`

在列表字段基础上多返回快照内容：

```json
{
  "questionContent": "题干…",
  "myAnswer": null,
  "aiAnswer": "AI 参考答案…",
  "dimensions": [ { "key": "depth", "name": "深度", "level": 2, "comment": "…" } ],
  "gaps": ["未提及偏向锁已废弃"],
  "nextAction": "先说时间线再补原因",
  "promptVersion": "v1"
}
```

`myAnswer` 未公开时为 `null`；`mine=true` 时永远返回自己的原文。

### 6.5 评论列表

`GET /posts/{id}/comments?page=1&size=20`

```json
{ "id": "3", "postId": "12", "userId": "2", "userName": "李四",
  "content": "这个总结挺到位", "mine": false, "createTime": "…" }
```

### 6.6 发表评论

`POST /posts/{id}/comments` → `{ "content": "…" }`，1~500 字，评论数 +1。

### 6.7 删除评论

`DELETE /comments/{id}`，仅作者本人或帖子作者可删，403 否则。

### 6.8 点赞 / 取消点赞

`POST /posts/{id}/like`、`DELETE /posts/{id}/like`，均幂等。
返回 `{ "liked": true, "likeCount": 9 }`。

---

## 7. 统计模块 `/stats`

`GET /stats/me?days=30`

```json
{
  "answerCount": 42,
  "evaluatedCount": 38,
  "avgScores": { "tech": 3.4, "logic": 3.1, "depth": 2.2, "expression": 3.6 },
  "weakestDimension": "depth",
  "streakDays": 5,
  "dailyCounts": [{ "date": "2026-11-14", "count": 3 }]
}
```

这是错题归因的出口——`weakestDimension` 直接回答"我该补哪块"。

---

## 8. 错误码细节

| code | 典型场景 |
|---|---|
| 400 | 参数缺失/格式错/作答少于 20 字 |
| 401 | 未带 token、token 过期 |
| 403 | 访问别人的作答 |
| 404 | 题目/作答不存在或已删除 |
| 409 | 已提交的作答被修改、草稿重复提交冲突 |
| 429 | AI 评估限流、SSE 并发流冲突 |
| 502 | 下游模型超时/返回非 JSON |

---

## 9. 实现顺序建议

1. 全局：统一返回体、异常处理器、JWT 拦截器、`Long→String` 序列化
2. 认证（register / login / me）
3. 题目 + 标签（列表、详情、新增）
4. 作答（草稿 → 提交，先不接 AI，提交后直接置 `SUBMITTED`）
5. 收藏（先落 MySQL，W5 再上 Redis）
6. AI 评估（W7，含 SSE）
7. 统计（W6）
8. 社区（W7 之后：先分享 + 列表 + 详情，再评论与点赞）
