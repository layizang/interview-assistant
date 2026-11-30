# AI 面试助手

自部署的 Java 后端面试练习工具：题库、作答、四维 AI 评估、SSE 流式结果、AI 学习助手、长期记忆与画像。
每个账号使用自己的 OpenAI 兼容 API（Base URL / API Key / 模型），适合自己部署后长期使用。

## 功能

- **题库**：增删改查、标签筛选、收藏、批量种子数据
- **作答**：草稿 → 提交 → 异步评估；四维评分（技术点 / 逻辑 / 深度 / 表达）、gaps、下一步动作
- **流式评估**：提交后通过 SSE 边生成边展示，失败可重新评估（每人每天 20 次）
- **AI 助手**：多会话聊天、基于对话出题、基于作答追问、会话归档
- **长期记忆**：评估知识片段、归档记忆、AI 画像、人格配置；聊天按相关度检索
- **多账号隔离**：每个账号独立的题库作答、会话、记忆、画像和 API 配置

## 技术栈

| 层 | 技术 |
|---|---|
| 后端 | JDK 21、Spring Boot 3.3.5、MyBatis-Plus 3.5.9、MySQL 8、Redis、JJWT |
| 前端 | Vue 3、Vite、axios（无 UI 库） |
| AI | 任意 OpenAI 兼容接口（DeepSeek / OpenAI / 通义兼容 / 本地 Ollama 等） |

## 目录

```
src/                后端源码（com.interview）
frontend/           Vue 3 前端
db/                 schema.sql / seed.sql / 迁移脚本
docs/               接口、设计、评估契约
deploy/             Nginx、systemd、环境变量示例
docs/deploy.md      2G 云服务器部署步骤
```

## 快速开始

### 1. 环境

- JDK 21、Maven 3.9+
- Node.js 18+（当前用 24 也可以）
- MySQL 8.0
- Redis（登录态白名单需要）

### 2. 建库

```bash
mysql -uroot -p --default-character-set=utf8mb4 < db/schema.sql
# 可选：演示账号 tester / demo，密码均为 abc12345
mysql -uroot -p --default-character-set=utf8mb4 < db/seed.sql
```

已有库升级时不要跑 `schema.sql`（会清库），按 `db/migrate-*.sql` 顺序执行。

### 3. 环境变量

```bash
MYSQL_USER=root
MYSQL_PASSWORD=你的数据库密码
JWT_SECRET=至少32字节的随机串
CONFIG_SECRET=用于加密用户APIKey的随机串
```

`CONFIG_SECRET` 不设时会回退 `JWT_SECRET`。**更换后已保存的用户 API Key 无法解密，需要用户重新填写。**

不需要在服务器上配置 LLM Key：每个用户在页面里填自己的。

### 4. 启动后端

```bash
mvn clean package
java -jar target/interview-assistant-1.0.0.jar
```

默认 `http://localhost:8080`。开发期也可以用 IDEA 直接运行启动类。

> Git Bash + 中文路径下 `mvn spring-boot:run` 可能报 ClassNotFoundException，用 `mvn package` + `java -jar` 可绕过。

### 5. 启动前端

```bash
cd frontend
npm install
npm run dev
```

打开 `http://localhost:5173`，`/api` 已代理到 8080。

### 6. 配置自己的 API

注册/登录 → 顶部「AI 设置」→ 填写：

- Base URL：如 `https://api.deepseek.com`
- 模型：如 `deepseek-flash`
- API Key：只提交一次，保存后页面只显示掩码

点「测试连接」确认可用。未配置时，评估、聊天、出题、归档都会返回 400。

## 生产部署

2G 内存云服务器的完整步骤（swap、MySQL/Redis 调参、Nginx、HTTPS、SSE）见 [`docs/deploy.md`](docs/deploy.md)。

现成文件：

- `deploy/nginx.conf`
- `deploy/interview-assistant.service`
- `deploy/env.example`

## 文档

- [`docs/api.md`](docs/api.md)：全部接口契约
- [`docs/assistant-design.md`](docs/assistant-design.md)：助手上下文、记忆、归档设计
- [`docs/eval-contract.md`](docs/eval-contract.md)：评估输入输出与 JSON 契约
- [`docs/eval-flow.md`](docs/eval-flow.md)：评估链路时序
- [`db/design-notes.md`](db/design-notes.md)：表结构与索引取舍

## 常见问题

**登录成功但刷新掉线**：检查 Redis 是否在跑。登录态 jti 存在 Redis，Redis 重启会让所有 token 失效。

**提交评估返回 400「尚未配置 LLM API」**：到「AI 设置」填写自己的 Base URL、Key 和模型。

**流式没有逐字输出**：Nginx 必须对该 location 关闭 `proxy_buffering`，见 `deploy/nginx.conf`。

**中文请求体 400**：Git Bash 命令行直接写中文可能按 GBK 发送，改用 UTF-8 文件 `--data-binary @file`。

**修改表结构后启动报错**：执行 `db/migrate-*.sql`，不要重跑 `schema.sql`。
