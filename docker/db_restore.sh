#!/usr/bin/env bash
set -euo pipefail

if [[ $# -lt 1 ]]; then
  echo "사용법: ./docker/db_restore.sh <backup_file.dump>"
  exit 1
fi

BACKUP_FILE="$1"
if [[ ! -f "$BACKUP_FILE" ]]; then
  echo "ERROR: 백업 파일이 없습니다: $BACKUP_FILE"
  exit 1
fi

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE="${COMPOSE:-docker compose}"
PROJECT_NAME="${PROJECT_NAME:-family}"

COMPOSE_FILE="${COMPOSE_FILE:-$PROJECT_ROOT/docker-compose.yml}"
if [[ ! -f "$COMPOSE_FILE" ]]; then
  echo "ERROR: docker-compose.yml 파일을 찾을 수 없습니다: $COMPOSE_FILE"
  exit 1
fi

COPT=(-p "$PROJECT_NAME" -f "$COMPOSE_FILE")

DB_NAME="${APP_DB_NAME:-family_platform}"

echo "Restoring '$BACKUP_FILE' into DB='$DB_NAME' (WARNING: clean/overwrite objects)"

# 백업 파일을 컨테이너로 스트림 전달해서 복구
cat "$BACKUP_FILE" | $COMPOSE "${COPT[@]}" exec -T postgres sh -c \
  "pg_restore -U ${PG_SUPERUSER:-family} -d ${DB_NAME} --clean --if-exists"

echo "OK"
