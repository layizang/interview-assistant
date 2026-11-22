# 评估链路一页图

一次提交从进到出，只看这一页。

```
[浏览器] POST /answers/8/submit
        │
        ▼
┌─ 同步 · Tomcat 线程 ────────────────────────────────────────────┐
│ AnswerServiceImpl.submit(8)                                    │
│   1. 查 Answer，校验：存在 / 本人 / 字数≥20 / 状态=DRAFT         │
│   2. UPDATE answer SET status=1 WHERE id=8 AND status=0（乐观）  │
│   3. UPDATE question SET answer_count=answer_count+1            │
│   4. 登记 afterCommit → evaluateAsync(8)                        │
│   5. 返回 { id:8, status:"SUBMITTED", submitTime }              │
└───────────────────────────┬────────────────────────────────────┘
                            │ 事务 commit 成功，触发 afterCommit
                            ▼
              evaluationExecutor.execute(() -> run(8))
                            │ 投递完立即返回，不等结果
                            ▼
┌─ 异步 · eval-1 线程 ───────────────────────────────────────────┐
│   6. 查材料                                                     │
│        Answer（确认 status=1）、Question.title、List<String>标签 │
│   7. 拼 userPrompt（普通字符串）                                 │
│        【题目】… 【标签】… 【我的作答】…                          │
│   8. INSERT llm_call_log(status=0) → 拿到 logId                 │
│   9. LlmClient.complete(systemPrompt, userPrompt)               │
│        Map → requestJson → POST /chat/completions → String      │
│        JSON 解析出 content / tokens → LlmResponse               │
│  10. UPDATE llm_call_log(status=1, tokens, latency)             │
│  11. EvaluationParser.parse(content)                            │
│        String → JSONObject → EvaluationResult（含四维校验）      │
│  12. EvaluationPersister.saveSuccess()  ← 短事务                 │
│        INSERT/UPDATE answer_evaluation（四维+gaps+raw_result）   │
│        UPDATE answer(status=2, ai_answer, evaluate_time)        │
└─────────────────────────────────────────────────────────────────┘
                            │
                            ▼
[浏览器] GET /answers/8
        → AnswerDetailVo（四维分数 + 评语，评语从 raw_result 里取）
```

## 失败分支

```
第 6~11 步任何一步抛异常
   ├─ answer.status = 3（FAILED）
   └─ llm_call_log.status = 2 + error_msg
        （logId 为 null 说明第 8 步都没成功，跳过更新）

队列满 · 投递阶段就失败
   └─ answer.status = 3（不让提交接口 500）
```

## 数据形状变化

| 步骤 | 手里的数据结构 | 为什么是这个形状 |
|---|---|---|
| 1 | `Answer` 实体 | 要判断状态、归属，做条件更新 |
| 7 | `String` userPrompt | 模型只收字符串 |
| 9 前 | `Map` → `String` requestJson | Java 对象组装请求，同时留档 |
| 9 后 | `LlmResponse` | 文本 + tokens + 耗时 + 请求体 |
| 11 | `EvaluationResult` | 校验过的、能直接写库的结构 |
| 12 | 两张表的行 | 评分可聚合，正文和评分分开 |
| 查询 | `AnswerDetailVo` | 前端要的形状 |

## 只需要记这 5 个名字

| 名字 | 一句话 |
|---|---|
| `submit()` | 改状态，登记回调 |
| `evaluateAsync()` | 把 answerId 丢进线程池 |
| `LlmClient` | 发 HTTP，收文本 |
| `EvaluationParser` | 文本变对象并校验 |
| `EvaluationPersister` | 两张表写入 |

其余类都是零件：配置（`LlmProperties` / `LlmClientConfig` / `AsyncConfig`）、盒子（`LlmResponse` / `EvaluationResult`）、字符串（`EvaluationPrompts`）、数据库（Entity / Mapper / VO）。

## 三个面试点

1. **afterCommit 投递**：保证异步线程读到的是已提交的 SUBMITTED
2. **LLM 调用不包事务**：一次几秒到几十秒，包住会长期占用连接
3. **日志先插后更**：status=0 先落库，进程崩了能看出"调用中"
