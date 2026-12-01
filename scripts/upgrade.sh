#!/usr/bin/env bash
# 升级数据库：先备份，再按参数顺序执行迁移脚本。
# 用法：
#   ENV_FILE=/etc/interview-assistant.env ./scripts/upgrade.sh db/migrate-2026-12-01-embedding-byok.sql
#   MYSQL_USER=interview MYSQL_PASSWORD=xxx ./scripts/upgrade.sh db/migrate-a.sql db/migrate-b.sql
set -euo pipefail

if [[ $# -eq 0 ]]; then
  echo "用法：$0 <migration.sql> [migration.sql ...]" >&2
  exit 1
fi

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="${ENV_FILE:-/etc/interview-assistant.env}"

if [[ -f "$ENV_FILE" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "$ENV_FILE"
  set +a
fi

: "${MYSQL_USER:?请设置 MYSQL_USER 或提供 ENV_FILE}"
: "${MYSQL_PASSWORD:?请设置 MYSQL_PASSWORD 或提供 ENV_FILE}"

DB="${MYSQL_DATABASE:-interview_assistant}"

echo "== 1/2 备份 =="
ENV_FILE="$ENV_FILE" "$ROOT/scripts/backup.sh"

echo "== 2/2 执行迁移 =="
for file in "$@"; do
  if [[ ! -f "$file" ]]; then
    echo "找不到迁移脚本：$file" >&2
    exit 1
  fi
  echo "apply $file"
  MYSQL_PWD="$MYSQL_PASSWORD" mysql -u"$MYSQL_USER" --default-character-set=utf8mb4 "$DB" < "$file"
done

echo "迁移完成。替换 jar / 前端 dist 后重启服务。"
