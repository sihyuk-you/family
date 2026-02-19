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
SCRIPT_NAME="$(basename "$0")"

usage() {
  cat <<EOF
사용법: ./$SCRIPT_NAME <command>

Commands:
  up            전체 기동 (백그라운드, --build 포함)
  build         앱 이미지 빌드
  down          전체 중지/삭제 (볼륨 유지)
  restart       재시작
  ps            상태 보기
  logs          전체 로그 (follow)
  logs-app      app 로그
  logs-db       postgres 로그
  update        build + up -d (업데이트)
  exec-db       postgres 컨테이너 psql 접속
  prune         사용 안 하는 이미지/캐시 정리(주의)
EOF
}

cmd="${1:-}"
case "$cmd" in
  up)
    $COMPOSE "${COPT[@]}" up -d --build
    ;;
  build)
    $COMPOSE "${COPT[@]}" build app
    ;;
  down)
    $COMPOSE "${COPT[@]}" down
    ;;
  restart)
    $COMPOSE "${COPT[@]}" restart
    ;;
  ps)
    $COMPOSE "${COPT[@]}" ps
    ;;
  logs)
    $COMPOSE "${COPT[@]}" logs -f --tail=200
    ;;
  logs-app)
    $COMPOSE "${COPT[@]}" logs -f --tail=200 app
    ;;
  logs-db)
    $COMPOSE "${COPT[@]}" logs -f --tail=200 postgres
    ;;
  update)
    $COMPOSE "${COPT[@]}" build app
    $COMPOSE "${COPT[@]}" up -d
    ;;
  exec-db)
    PGUSER="${PG_SUPERUSER:-family}"
    PGDB="${PG_SUPERDB:-family_platform}"
    $COMPOSE "${COPT[@]}" exec postgres psql -U "$PGUSER" -d "$PGDB"
    ;;
  prune)
    echo "주의: 사용하지 않는 이미지/캐시를 정리합니다."
    docker system prune -af
    ;;
  *)
    usage
    exit 1
    ;;
esac
