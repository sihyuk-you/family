#!/usr/bin/env bash
set -euo pipefail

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

BACKUP_DIR="${BACKUP_DIR:-$PROJECT_ROOT/backups}"
mkdir -p "$BACKUP_DIR"

DB_NAME="${APP_DB_NAME:-family_platform}"
TS="$(date +%Y%m%d%H%M%S)"
OUT="$BACKUP_DIR/backup_${TS}.dump"

echo "Backing up DB='$DB_NAME' -> $OUT"

# pg_dump는 postgres 컨테이너에서 실행해서 stdout으로 뽑고, 호스트 파일로 저장
$COMPOSE "${COPT[@]}" exec -T postgres sh -c \
  "pg_dump -U ${PG_SUPERUSER:-family} -d ${DB_NAME} -F c" > "$OUT"

echo "OK: $OUT"
