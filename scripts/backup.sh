#!/usr/bin/env bash
# 备份数据库。用法：
#   MYSQL_USER=interview MYSQL_PASSWORD=xxx ./scripts/backup.sh
#   ENV_FILE=/etc/interview-assistant.env ./scripts/backup.sh
#   BACKUP_DIR=/var/backups/interview ./scripts/backup.sh
set -euo pipefail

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
DIR="${BACKUP_DIR:-./backups}"
mkdir -p "$DIR"
FILE="$DIR/${DB}-$(date +%Y%m%d-%H%M%S).sql"

MYSQL_PWD="$MYSQL_PASSWORD" mysqldump --single-transaction --default-character-set=utf8mb4 \
  -u"$MYSQL_USER" "$DB" > "$FILE"

echo "已备份：$FILE"
