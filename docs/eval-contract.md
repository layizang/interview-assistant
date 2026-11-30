# 评估链路契约 v1

状态：**已确认（2026-11-22）**。LlmClient、prompt 模板、解析器都按这份实现。
对应 `docs/api.md` 4.3 / 4.5 / 4.6 / 4.7 / 4.8。
2026-11-30 起 prompt 升到 v2：接入用户人格，只影响 `text` 的语气/称呼，不改评分。

---

## 1. 输入

本次评估喂给模型四样东西：

```
【系统 prompt】
评分规则 + 用户人格（callMe / background / toneExtra / personaExtra，可为空）+ 硬约束（最后）

【题目】
{synchronized 的锁升级过程}

【标签】
Java, 并发

【我的作答】
{用户 answer.content 原文}
```

- 不传题干正文之外的东西，不传参考答案（库里没有），不传历史作答、AI 画像与记忆检索。
- 标签为空时整段省略，不传空行。
- 人格只影响 `text` 的称呼、语气和鼓励方式；四维 `level`、`gaps`、`nextAction`、JSON 结构不受影响。
- 人格在异步线程按 `answer.user_id` 查 `user_ai_profile`，不依赖登录态。

---

## 2. 输出格式

### 2.1 统一 JSON 信封

所有 LLM 业务共用一个顶层结构，**第一个键固定为 `type`**：

```json
{
  "type": "EVALUATE_ANSWER",
  "text": "可直接展示给用户的正文",
  "dimensions": { "...": "随 type 变化" }
}
```

- `type`：本次请求的类型。第一阶段只有 `EVALUATE_ANSWER`；寒假的闲聊预留 `CHAT`，payload 届时再定。
- `text`：统一的展示字段。答题时就是参考答案正文（对应 api.md 的 `aiAnswer`），闲聊时是回复内容。**AI 的人格化表达也放在 `text` 里**，不再单独拆聊天字段。
- 其余键随 `type` 变化。
- **边界**：人格只影响 `text` 的语气、称呼、鼓励方式，不影响四维评分锚点、`gaps` 判定和 JSON 结构。评分必须保持与人格无关，否则统计和重新评估会失真。
- 请求带 `response_format={"type":"json_object"}`，system prompt 里明确出现「JSON」（部分厂商的 json mode 强制要求）。
- 若部署的兼容端点不支持 json mode 与流式同时开启，退回「prompt 约束 + 纯 JSON 文本」，解析器不变。

**为什么不用「正文 + `<<<JSON>>>` + JSON」**：以后要接闲聊，统一 JSON 信封只需要一套解析器——先读 `type`，再按类型取字段。分隔符方案每加一种业务就要多一套切分逻辑。

### 2.2 答题 payload

```json
{
  "type": "EVALUATE_ANSWER",
  "text": "先说结论——synchronized 的锁升级是单向的……",
  "dimensions": {
    "tech":       { "level": 4, "comment": "覆盖了锁升级主干" },
    "logic":      { "level": 3, "comment": "顺序清楚，缺收尾" },
    "depth":      { "level": 2, "comment": "没讲偏向锁废弃" },
    "expression": { "level": 4, "comment": "简洁" }
  },
  "gaps": ["未提及偏向锁已废弃", "未说明锁升级不可逆"],
  "nextAction": "下次答锁相关题先给时间线，再补底层原因"
}
```

- 键顺序建议 `type → text → dimensions → gaps → nextAction`，流式时能尽早开始展示正文；**服务端不依赖顺序**。
- 寒假的 `CHAT` 只在 `type` + `text` 上有约定，其余键届时补。

硬约束：

| 字段 | 约束 |
|---|---|
| `type` | 必须是 `EVALUATE_ANSWER` |
| `text` | 正文建议 ≤ 800 字，不设硬下限；纯文本，禁止 markdown 代码块/标题/列表符号；人格化表达也在这里 |
| `level` | 整数 1~5，不允许小数、字符串 |
| `comment` | 每个维度必填，≤ 40 字 |
| `gaps` | **0~5 条**，每条 ≤ 20 字；作答确实完整时返回 `[]`，禁止为凑数编缺点 |
| `nextAction` | ≤ 100 字，一个可执行动作；没有明显缺失时可以是空字符串 |

- **不要求「必须扣分」**：作答完整准确时，四个 `level` 可以都是 5、`gaps` 为 `[]`、`nextAction` 为空。评估的目的是定位真实短板，不是制造短板。

### 2.3 流式怎么展示正文

JSON 流式输出不能直接扔给前端。服务端边收边做一个小的**字符串字段提取器**：

1. 在缓冲区里定位 `"text"` 键及其后的开引号；
2. 从这里逐个产出字符串内容，处理 `\"`、`\\`、`\n`、`\uXXXX`；
3. 遇到未转义的 `"` 结束，之后不再产出 chunk；
4. 整个响应结束后，再用 `JSONUtil.parseObj` 解析完整 JSON，拿 `dimensions/gaps/nextAction` 发 `done`。

- 提取器只依赖 `"text"` 键名，与 `type` 无关，寒假闲聊链路直接复用。
- 将来人格化表达也写在 `text` 里，流式路径不用改。
- `type` 要求最先出现，是为了服务端尽早确定这次响应的处理方式；即便模型没遵守顺序，提取器仍能工作，只是正文展示开始得更晚。
- 非流式链路（4.3 投递 / 4.6 轮询）不经过提取器，拿到全文后直接解析。

---

## 3. 四维定义与评分锚点

| key | 名称 | 看什么 |
|---|---|---|
| tech | 技术点覆盖 | 这道题该答的关键点答到了几个 |
| logic | 逻辑顺序 | 有没有结构：先讲什么后讲什么、因果关系是否成立 |
| depth | 深度 | 是背结论还是讲得清原理、边界、为什么 |
| expression | 表达 | 是否简洁、准确、无废话 |

统一锚点（四个维度共用，避免各维度各写一套标准）：

| 分 | 含义 |
|---|---|
| 5 | 完整、准确，还讲到了边界或延伸 |
| 4 | 主干完整准确，缺边角 |
| 3 | 主干基本对，有遗漏或小错误 |
| 2 | 只覆盖零散点，有明显错误 |
| 1 | 基本没答到，或方向错了 |

评分纪律（写进 system prompt）：

1. 只看作答本身，不因为题目难/简单调分。
2. 不脑补用户没写的内容。
3. `gaps` 必须能在用户原文里指出来，不能编。
4. 评分只允许整数。
5. 答得好就如实给高分：完整准确时四个维度都可以是 5，`gaps` 可以是空数组，不为了显得严格而挑错。

---

## 4. 请求参数

```json
{
  "model": "${LLM_MODEL}",
  "messages": [
    { "role": "system", "content": "<system prompt v1>" },
    { "role": "user",   "content": "<按第 1 节拼的输入>" }
  ],
  "temperature": 0.3,
  "max_tokens": 2000,
  "response_format": { "type": "json_object" },
  "stream": false
}
```

- `temperature=0.3`：评分要稳定，不要发散。
- `max_tokens=2000`：正文 800 字 + JSON，中文约 1 token/字，留余量。
- 流式请求额外带 `stream_options: { "include_usage": true }`，tokens 取最后一个 chunk 的 `usage`。
- 每次调用把 `messages` 原样存进 `llm_call_log.request_json`，**不存 API key**。

---

## 5. 落库映射

| 模型输出 / 调用信息 | 落库位置 |
|---|---|
| `text` | `answer.ai_answer`（**不在 evaluation 表**） |
| `dimensions.tech.level` | `answer_evaluation.tech_level` |
| `dimensions.logic.level` | `answer_evaluation.logic_level` |
| `dimensions.depth.level` | `answer_evaluation.depth_level` |
| `dimensions.expression.level` | `answer_evaluation.expression_level` |
| `gaps` 数组 | `answer_evaluation.gaps`，存 JSON 字符串 |
| `nextAction` | `answer_evaluation.next_action` |
| 完整 JSON（含 `type` / `text` / 四个 `comment`） | `answer_evaluation.raw_result` |
| 调用记录 id | `answer_evaluation.llm_call_id` |
| prompt 版本 | `answer_evaluation.prompt_version = 'v1'` |

### 5.1 维度评语 `comment` 不单独建列

**已确认（2026-11-22）**：`answer_evaluation` 只拆「要聚合、要索引」的数值列（四维分数），`comment` 是展示文案，随完整 JSON 进 `raw_result`，读取时解析：

```java
String raw = evaluation.getRawResult();
String comment = JSONUtil.getByPath(raw, "dimensions.tech.comment", "");
```

代价是 4.5/4.6 组装 VO 时多一次 JSON 解析（单行，成本可忽略）。老版本 prompt 产出的 raw 没有该字段时取空串。

---

## 6. 调用记录与失败处理

`llm_call_log` 每个请求一行，**先插后更**：

1. 发请求前 `insert`：`status=0`（调用中）、`biz_type=EVALUATE_ANSWER`、`biz_id=answer.id`、`request_json`、`model`、`prompt_version`。
2. 成功后 `update`：`status=1`、`response_raw`、tokens、`latency_ms`、`cost`。
3. 失败后 `update`：`status=2`、`error_msg`（≤500 字）、`latency_ms`。

失败分类：

| 情况 | 处理 |
|---|---|
| 网络超时 / 5xx | 同一请求内重试 1 次；两次都失败 → `answer.status=FAILED` |
| 4xx（key 错、模型不存在） | 不重试，直接 FAILED，`error_msg` 写明 |
| JSON 解析失败 / `type` 不对 / level 越界 | 不重试，FAILED，`raw_result` 照样保留，供 4.8 重新评估排查 |

- `cost`：未配置单价时统一记 0，不猜价格。
- tokens 取响应的 `usage.prompt_tokens` / `completion_tokens`。

---

## 7. 版本管理

- 每次改 system prompt 或输出格式，`prompt_version` 升一版（`v1` → `v2`），代码里用常量，不许散落字符串。
- 老数据保留旧版本号，统计面板可以按版本对比均分，判断改 prompt 是变好还是变坏。

---

## 8. system prompt v1（草稿）

```text
你是一名 Java 后端面试官，正在评估候选人对一道面试题的口头回答。

只输出一个 JSON 对象，不要 markdown 代码块，不要 JSON 之外的任何文字。
键的顺序固定为：type、text、dimensions、gaps、nextAction。

结构：
{"type":"EVALUATE_ANSWER","text":"","dimensions":{"tech":{"level":1,"comment":""},"logic":{"level":1,"comment":""},"depth":{"level":1,"comment":""},"expression":{"level":1,"comment":""}},"gaps":[""],"nextAction":""}

字段要求：
- type 固定为 "EVALUATE_ANSWER"。
- text：参考答案正文。直接讲解，不客套；针对候选人这次回答的漏洞来补，不要写通用的标准答案；纯文本，不用 markdown 标题、列表符号或代码块；建议不超过 800 字，不强制下限。
- dimensions 四个维度：tech 技术点覆盖、logic 逻辑顺序、depth 深度、expression 表达。
- level 是 1~5 的整数。锚点：5 = 完整准确且讲了边界；4 = 主干完整准确、缺边角；3 = 主干基本对、有遗漏或小错；2 = 只有零散点、有明显错误；1 = 基本没答到或方向错。
- comment 不超过 40 字，说明为什么给这个分。
- gaps 写 0~5 条具体缺失点，每条不超过 20 字，必须能从候选人原话里指出来。候选人回答确实完整时返回空数组 []，不要为了显得严格而编造缺点。
- nextAction 写一个可执行动作，不超过 100 字；没有明显缺失时可以填空字符串。

只用候选人提供的题目、标签和回答作为依据，不脑补，不虚构。评分只允许整数。
如果候选人的回答已经完整、准确，如实给 5 分，不要刻意挑错。
```

---

## 9. 待确认项

1. ~~输出格式~~ **已确认（2026-11-22）：统一 JSON 信封，首键 `type`，答题/聊天共用，展示文本统一用 `text` 字段。**
2. ~~`comment` 存 `raw_result`、不单独建列~~ **已确认（2026-11-22）：不建列，存 `raw_result`。**
3. ~~`gaps` 1~5 条、`text` 200~800 字~~ **已确认（2026-11-22）：放宽约束——`gaps` 0~5 条、允许空数组，`text` 只设上限；答得完美时不强制找缺点。**
4. ~~新增 `chat` 字段~~ **已撤回（2026-11-22）：人格化表达并入 `text`，不再单独拆字段；人格只影响表达，不影响评分。**
