# AI 面试助手

[![CI](https://github.com/layizang/interview-assistant/actions/workflows/ci.yml/badge.svg)](https://github.com/layizang/interview-assistant/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

自部署的 Java 后端面试练习工具：题库、作答、四维 AI 评估、AI 学习助手、长期记忆与画像。

A self-hosted interview practice tool for Java backend learners. Bring your own OpenAI-compatible
LLM and embedding API; all data stays on your server.

## 适合谁

- 想每天刷 Java 后端面试题，并希望 AI 按技术点、逻辑、深度、表达四个维度给反馈的人
- 有一台 2G 小服务器，愿意自己部署个人工具的人
- 想读一份完整的 Java + LLM 应用实现（评估链路、SSE、RAG 记忆、画像）的人

**不适合**：多人协作的团队题库、需要高可用/多实例的生产系统、不想配置 API Key 的人。

## 功能

- **题库**：增删改查、标签筛选、收藏、批量种子数据
- **作答与评估**：草稿 → 提交 → 异步评估；四维评分、gaps、下一步建议；SSE 流式展示
- **AI 助手**：多会话聊天、基于对话出题、基于作答追问、会话归档
- **长期记忆**：评估知识片段、归档记忆、AI 画像；记忆与画像都支持 embedding 相似度匹配，未配置时退回关键词检索
- **画像 v3**：同一特征被多次归档印证后才生效，未达门槛的候选对用户隐藏
- **多账号隔离**：每个账号独立的题库、作答、会话、记忆、画像和 API 配置
- **手机端**：底部 Tab、会话抽屉、全屏聊天

## 界面

桌面端：

![首页](docs/images/home.jpg)
![作答评估](docs/images/answer.jpg)
![AI 助手](docs/images/assistant.jpg)
![人格设置](docs/images/persona.jpg)

手机端：

| 首页 | AI 助手 |
|---|---|
| ![手机首页](docs/images/mobile-home.jpg) | ![手机助手](docs/images/mobile-assistant.jpg) |

## 快速开始（Docker）

需要 Docker 与 Docker Compose。

```bash
git clone https://github.com/layizang/interview-assistant.git
cd interview-assistant
cp .env.example .env
# 编辑 .env：至少改 MYSQL_PASSWORD、MYSQL_ROOT_PASSWORD、JWT_SECRET
docker compose up -d --build
```

打开 `http://localhost:8080`，注册账号后在「我的 → AI 设置」里填自己的 LLM 配置：

- Base URL：如 `https://api.deepseek.com`
- 模型：如 `deepseek-flash`
- API Key：只提交一次，保存后页面只显示掩码

Embedding 是可选项，不填也能用：画像与记忆匹配退回字符/关键词相似度。
DeepSeek 没有 embedding 接口，需要另填通义、OpenAI、SiliconFlow 或本地 Ollama 的兼容地址。

## 手动部署

环境：JDK 21、Maven 3.9+、Node.js 18+、MySQL 8、Redis。

```bash
mysql -uroot -p --default-character-set=utf8mb4 < db/schema.sql

mvn clean package
java -jar target/interview-assistant-1.0.0.jar

cd frontend && npm install && npm run build
```

前端 `dist` 交给 Nginx 托管，配置见 `deploy/nginx.conf`；/api 反代到 8080，SSE 必须关闭 `proxy_buffering`。
2G 云服务器的完整步骤（swap、MySQL/Redis 调参、systemd、HTTPS）见 [`docs/deploy.md`](docs/deploy.md)。

## 配置

| 配置 | 位置 | 说明 |
|---|---|---|
| LLM（Base URL / Key / 模型） | 页面「AI 设置」 | 每个用户自己的，AES-GCM 加密存库 |
| Embedding（可选） | 页面「AI 设置」 | 用于画像与记忆相似度匹配 |
| `JWT_SECRET` / `CONFIG_SECRET` | 环境变量 | JWT 签名、API Key 加密 |
| `assistant.impression.*` | `application.yml` | 印证次数、相似度阈值 |
| `assistant.memory.*` | `application.yml` | 记忆向量阈值、扫描条数 |

## 技术栈

| 层 | 技术 |
|---|---|
| 后端 | JDK 21、Spring Boot 3.3、MyBatis-Plus 3.5、MySQL 8、Redis、JJWT |
| 前端 | Vue 3、Vite、axios（无 UI 库） |
| AI | 任意 OpenAI 兼容接口（LLM 与 embedding 分开配置） |

## 目录

```
src/                后端源码
frontend/           Vue 3 前端
db/                 schema.sql / seed.sql / 迁移脚本
docs/               接口、设计、评估契约、部署
deploy/             Nginx、systemd、环境变量示例
docker-compose.yml  MySQL + Redis + App + Nginx
```

## 文档

- [`docs/api.md`](docs/api.md)：全部接口契约
- [`docs/assistant-design.md`](docs/assistant-design.md)：助手上下文、记忆、画像、归档设计
- [`docs/eval-contract.md`](docs/eval-contract.md)：评估输入输出与 JSON 契约
- [`docs/deploy.md`](docs/deploy.md)：服务器部署与升级
- [`CHANGELOG.md`](CHANGELOG.md)

## 升级

1. 先备份数据库
2. 按版本顺序执行 `db/migrate-*.sql`，不要重跑 `schema.sql`（会清库）
3. 替换 jar 与前端 dist，重启服务

本机部署可以用脚本，升级会自动先备份：

```bash
ENV_FILE=/etc/interview-assistant.env ./scripts/backup.sh
ENV_FILE=/etc/interview-assistant.env ./scripts/upgrade.sh db/migrate-2026-12-01-embedding-byok.sql
```

Docker 部署：

```bash
docker compose exec -T mysql mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" interview_assistant > backup.sql
docker compose exec -T mysql mysql -uroot -p"$MYSQL_ROOT_PASSWORD" interview_assistant < db/migrate-xxx.sql
docker compose up -d --build
```

## 安全说明

- 这是个人自部署工具，默认没有管理员后台、邀请码和聊天限流；公网部署请自行加访问控制
- 用户填写的 LLM / embedding Base URL 会被后端请求，请只部署给自己信任的人使用
- 对话、作答、记忆和画像会发送到用户自己配置的模型服务；介意隐私可指向本地 Ollama
- 示例配置使用 HTTP；公网使用请配 HTTPS（`docs/deploy.md` 有 certbot 步骤）
- `db/seed.sql` 含演示账号（tester / demo，密码 abc12345），只用于本地体验，公网部署不要导入

## License

[MIT](LICENSE)
