#!/usr/bin/env bash
# dashboard(Next.js 개발 서버)를 백그라운드 프로세스로 관리한다. 작업 공간 루트의 Makefile 이 부른다.
#
#   scripts/dashboard.sh start | stop | restart | status | logs
#
# 환경 변수
#   DASHBOARD_PORT  기본 3001 (3000 은 Grafana)
#   API_URL         기본 http://localhost:8080   (dashboard 서버가 부르는 api)
#   TEMPO_URL       기본 http://localhost:3200   (트레이스 조회)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APP_DIR="$ROOT/dashboard"
RUN_DIR="$ROOT/.run"
PID_FILE="$RUN_DIR/dashboard.pid"
LOG_FILE="$RUN_DIR/dashboard.log"
PORT="${DASHBOARD_PORT:-3001}"
URL="http://localhost:${PORT}"
export API_URL="${API_URL:-http://localhost:8080}"
export TEMPO_URL="${TEMPO_URL:-http://localhost:3200}"

running_pid() {
  [[ -f "$PID_FILE" ]] || return 1
  local pid
  pid=$(cat "$PID_FILE")
  if kill -0 "$pid" 2>/dev/null; then
    echo "$pid"
  else
    rm -f "$PID_FILE"
    return 1
  fi
}

port_pids() {
  lsof -tiTCP:"$PORT" -sTCP:LISTEN 2>/dev/null || true
}

start() {
  if pid=$(running_pid); then
    echo "dashboard 가 이미 실행 중입니다 (pid $pid) $URL"
    return 0
  fi
  if [[ -n "$(port_pids)" ]]; then
    echo "포트 $PORT 를 다른 프로세스가 쓰고 있습니다." >&2
    lsof -iTCP:"$PORT" -sTCP:LISTEN -n -P >&2 || true
    exit 1
  fi
  if [[ ! -d "$APP_DIR/node_modules" ]]; then
    echo "dashboard 의존성 설치 (npm ci)..."
    (cd "$APP_DIR" && npm ci --no-audit --no-fund)
  fi
  mkdir -p "$RUN_DIR"
  echo "dashboard 시작 (port=$PORT, api=$API_URL, tempo=$TEMPO_URL, log=${LOG_FILE#$ROOT/})"
  (
    cd "$APP_DIR"
    nohup ./node_modules/.bin/next dev -p "$PORT" > "$LOG_FILE" 2>&1 &
    echo $! > "$PID_FILE"
  )
  for _ in $(seq 1 60); do
    if curl -s -o /dev/null -w '%{http_code}' "$URL" 2>/dev/null | grep -q '^200$'; then
      echo "dashboard ready (pid $(cat "$PID_FILE")) $URL"
      return 0
    fi
    if ! running_pid >/dev/null; then
      echo "dashboard 가 시작하다 종료됐습니다. 마지막 로그:" >&2
      tail -n 30 "$LOG_FILE" >&2
      exit 1
    fi
    sleep 1
  done
  echo "dashboard 가 60초 안에 준비되지 않았습니다. 로그: $LOG_FILE" >&2
  exit 1
}

stop() {
  local quiet="${1:-}"
  local pid
  if ! pid=$(running_pid); then
    [[ "$quiet" == "--quiet" ]] || echo "dashboard 가 실행 중이 아닙니다."
    return 0
  fi
  echo "dashboard 종료 (pid $pid)..."
  # next dev 는 실제 서버를 자식 프로세스로 띄운다. 자식까지 함께 끈다.
  local children
  children=$(pgrep -P "$pid" 2>/dev/null || true)
  kill "$pid" $children 2>/dev/null || true
  for _ in $(seq 1 20); do
    if ! kill -0 "$pid" 2>/dev/null && [[ -z "$(port_pids)" ]]; then
      rm -f "$PID_FILE"
      echo "dashboard stopped"
      return 0
    fi
    sleep 0.5
  done
  echo "10초 안에 끝나지 않아 강제 종료합니다." >&2
  kill -9 "$pid" $children 2>/dev/null || true
  rm -f "$PID_FILE"
}

status() {
  if pid=$(running_pid); then
    echo "dashboard        running   pid $pid  $URL"
  else
    echo "dashboard        stopped"
  fi
}

logs() {
  [[ -f "$LOG_FILE" ]] || { echo "로그가 없습니다: $LOG_FILE" >&2; exit 1; }
  tail -n 100 -f "$LOG_FILE"
}

case "${1:-}" in
  start) start ;;
  stop) stop ;;
  restart) stop --quiet; start ;;
  status) status ;;
  logs) logs ;;
  *) echo "사용법: $0 {start|stop|restart|status|logs}" >&2; exit 2 ;;
esac
