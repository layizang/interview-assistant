# 2G 云服务器部署

目标：Ubuntu 22.04/24.04、2G 内存、手机可访问。前端静态文件由 Nginx 托管，后端跑在 8080，
MySQL 和 Redis 只监听本机。

## 1. 安装依赖

```bash
sudo apt update
sudo apt install -y openjdk-21-jre-headless mysql-server redis-server nginx certbot python3-certbot-nginx
```

## 2. 加 swap（2G 内存必做）

```bash
sudo fallocate -l 2G /swapfile
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab

free -h   # 确认 Swap 有 2G
```

## 3. MySQL

编辑 `/etc/mysql/mysql.conf.d/mysqld.cnf`，在 `[mysqld]` 下加：

```ini
innodb_buffer_pool_size = 128M
performance_schema = OFF
max_connections = 50
```

重启并建库：

```bash
sudo systemctl restart mysql

mysql -uroot -p --default-character-set=utf8mb4 < db/schema.sql

# 建一个只给应用用的账号（密码换成自己的）
mysql -uroot -p <<'SQL'
CREATE USER 'interview'@'127.0.0.1' IDENTIFIED BY 'change-me';
GRANT ALL PRIVILEGES ON interview_assistant.* TO 'interview'@'127.0.0.1';
FLUSH PRIVILEGES;
SQL
```

不要把 MySQL 暴露到公网，`bind-address` 保持 `127.0.0.1`。

## 4. Redis

编辑 `/etc/redis/redis.conf`：

```ini
bind 127.0.0.1 ::1
maxmemory 64mb
maxmemory-policy noeviction
```

```bash
sudo systemctl restart redis-server
redis-cli ping   # PONG
```

登录态存在 Redis，清空 Redis 等于所有人掉线。

## 5. 应用目录与环境变量

```bash
sudo useradd -r -s /usr/sbin/nologin interview
sudo mkdir -p /opt/interview-assistant/frontend
sudo chown -R interview:interview /opt/interview-assistant
```

本地构建后上传（2G 服务器不建议跑 Maven/npm 构建）：

```bash
# 本机
mvn clean package
cd frontend && npm ci && npm run build

# 上传
scp target/interview-assistant-1.0.0.jar user@server:/opt/interview-assistant/
scp -r frontend/dist user@server:/opt/interview-assistant/frontend/
```

创建 `/etc/interview-assistant.env`（参考 `deploy/env.example`）：

```ini
MYSQL_USER=interview
MYSQL_PASSWORD=change-me
JWT_SECRET=至少32字节随机串
CONFIG_SECRET=另一个随机串
```

```bash
sudo chmod 600 /etc/interview-assistant.env
sudo chown interview:interview /etc/interview-assistant.env
```

**不需要配置 LLM Key**。每个用户在页面「AI 设置」里填自己的 Base URL、API Key 和模型；
后端用 `CONFIG_SECRET` 加密后存库。`CONFIG_SECRET` 必须固定，换了之后用户要重新填 Key。

## 6. systemd

```bash
sudo cp deploy/interview-assistant.service /etc/systemd/system/
# 从 Windows 上传时去掉 CRLF，否则 systemd 会报 Missing '='
sudo sed -i 's/\r$//' /etc/systemd/system/interview-assistant.service
sudo systemctl daemon-reload
sudo systemctl enable --now interview-assistant
sudo systemctl status interview-assistant
journalctl -u interview-assistant -f
```

## 7. Nginx

```bash
sudo cp deploy/nginx.conf /etc/nginx/conf.d/interview-assistant.conf
sudo sed -i 's/your.domain.com/你的域名/' /etc/nginx/conf.d/interview-assistant.conf
sudo nginx -t
sudo systemctl reload nginx
```

配置文件里 `/api/` 已经关闭 `proxy_buffering`，这是 SSE 逐字输出必须的。

## 8. HTTPS

```bash
sudo certbot --nginx -d 你的域名
```

手机访问必须走 HTTPS；没有域名可以用内网穿透，但同样建议开 TLS。

## 9. 防火墙

```bash
sudo ufw allow 22
sudo ufw allow 80
sudo ufw allow 443
sudo ufw enable
sudo ufw status
```

只开 22/80/443；3306 和 6379 不对外。

## 10. 升级

```bash
sudo systemctl stop interview-assistant
# 上传新 jar / dist，按需执行 db/migrate-*.sql
sudo systemctl start interview-assistant
sudo systemctl reload nginx
```

数据库升级只跑 `db/migrate-*.sql`，不要重跑 `schema.sql`。

v3 画像（2026-12-01）需要先执行迁移再启动新版本，否则画像查询会缺列：

```bash
mysql -uroot -p --default-character-set=utf8mb4 < db/migrate-2026-12-01-impression-v3.sql
mysql -uroot -p --default-character-set=utf8mb4 < db/migrate-2026-12-01-embedding-byok.sql
mysql -uroot -p --default-character-set=utf8mb4 < db/migrate-2026-12-01-memory-embedding.sql
```

embedding 是可选的，由每个用户在「AI 设置」里填自己的服务，不需要部署者配置环境变量。
不填时画像按 trait + 字符 bigram 匹配，归档照常工作。

## 11. 备份

```bash
mysqldump --single-transaction -uroot -p interview_assistant > backup-$(date +%F).sql
```

建议加一条 cron，至少每天一次；Redis 只是登录态，不需要备份。

## 12. 排障

| 现象 | 排查 |
|---|---|
| 页面能开，接口 502 | `systemctl status interview-assistant`，看 8080 是否起来 |
| 登录成功但刷新掉线 | Redis 是否在跑、`maxmemory` 是否满 |
| 评估/聊天报 400「尚未配置 LLM API」 | 用户到「AI 设置」填写，或检查 `CONFIG_SECRET` 是否换过 |
| SSE 不逐字输出 | Nginx 是否漏了 `proxy_buffering off` |
| 启动 OOM | 确认 `-Xmx512m`、swap 已开、MySQL buffer pool 128M |
| 中文 400 | 客户端请求体不是 UTF-8；curl 用 `--data-binary @file` |
