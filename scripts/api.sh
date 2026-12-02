#!/usr/bin/env bash
# api 를 백그라운드 프로세스로 관리한다. 작업 공간 루트의 Makefile 이 부른다.
#
#   scripts/api.sh start     빌드(bootJar) → 백그라운드 실행 → health UP 까지 대기
#   scripts/api.sh stop      종료(SIGTERM, 안 끝나면 SIGKILL)
#   scripts/api.sh restart
#   scripts/api.sh status
#   scripts/api.sh logs      로그 따라보기
#
# 환경 변수
#   API_PROFILES                 기본 otel
#   OTEL_EXPORTER_OTLP_ENDPOINT  기본 http://localhost:4318
#   API_PORT                     기본 8080
#   DB_URL / DB_USERNAME / DB_PASSWORD 는 그대로 api 에 전달된다
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
API_DIR="$ROOT/api"
RUN_DIR="$ROOT/.run"
PID_FILE="$RUN_DIR/api.pid"
LOG_FILE="$RUN_DIR/api.log"
JAR="$API_DIR/build/libs/api.jar"

API_PROFILES="${API_PROFILES:-otel}"
API_PORT="${API_PORT:-8080}"
export OTEL_EXPORTER_OTLP_ENDPOINT="${OTEL_EXPORTER_OTLP_ENDPOINT:-http://localhost:4318}"
# 대시보드 시나리오가 실행 전에 부르는 데이터 초기화(POST /internal/data-reset). 로컬 전용
export DATA_RESET_ENABLED="${DATA_RESET_ENABLED:-true}"
HEALTH_URL="http://localhost:${API_PORT}/actuator/health"
START_TIMEOUT_SECONDS="${START_TIMEOUT_SECONDS:-90}"

java_bin() {
  # Gradle toolchain 과 같은 JDK 21 을 우선 쓴다(macOS). 없으면 PATH 의 java.
  if [[ -x /usr/libexec/java_home ]] && home=$(/usr/libexec/java_home -v 21 2>/dev/null); then
    echo "$home/bin/java"
  else
    echo java
  fi
}

running_pid() {
  [[ -f "$PID_FILE" ]] || return 1
  local pid
  pid=$(cat "$PID_FILE")
  if kill -0 "$pid" 2>/dev/null; then
    echo "$pid"
  else
    rm -f "$PID_FILE"   # 이미 죽은 프로세스의 pid 파일
    return 1
  fi
}

start() {
  if pid=$(running_pid); then
    echo "api 가 이미 실행 중입니다 (pid $pid). 새 코드로 띄우려면 restart."
    return 0
  fi
  if lsof -iTCP:"$API_PORT" -sTCP:LISTEN -n -P >/dev/null 2>&1; then
    echo "포트 $API_PORT 를 다른 프로세스가 쓰고 있습니다. (IDE 에서 띄운 api 인지 확인)" >&2
    lsof -iTCP:"$API_PORT" -sTCP:LISTEN -n -P >&2 || true
    exit 1
  fi

  echo "api 빌드 (bootJar)..."
  (cd "$API_DIR" && ./gradlew -q bootJar)

  mkdir -p "$RUN_DIR"
  echo "api 시작 (profiles=$API_PROFILES, OTLP=$OTEL_EXPORTER_OTLP_ENDPOINT, log=${LOG_FILE#$ROOT/})"
  # 작업 디렉터리를 api/ 로 둬야 기본 H2 경로(./data/api)가 ./gradlew bootRun 과 같다.
  # nohup 을 단독 명령으로 백그라운드에 보내야 $! 가 java 프로세스의 pid 가 된다
  # (`cd && nohup ... &` 처럼 묶으면 $! 는 감싼 서브셸의 pid 라 stop 이 java 를 못 끈다).
  local java
  java="$(java_bin)"
  (
    cd "$API_DIR"
    nohup "$java" -jar "$JAR" --spring.profiles.active="$API_PROFILES" --server.port="$API_PORT" \
      > "$LOG_FILE" 2>&1 &
    echo $! > "$PID_FILE"
  )

  local deadline=$(( $(date +%s) + START_TIMEOUT_SECONDS ))
  until curl -sf "$HEALTH_URL" 2>/dev/null | grep -q '"UP"'; do
    if ! running_pid >/dev/null; then
      echo "api 가 시작하다 종료됐습니다. 마지막 로그:" >&2
      tail -n 30 "$LOG_FILE" >&2
      exit 1
    fi
    if (( $(date +%s) >= deadline )); then
      echo "api 가 ${START_TIMEOUT_SECONDS}초 안에 준비되지 않았습니다. 로그: $LOG_FILE" >&2
      exit 1
    fi
    sleep 1
  done
  echo "api ready (pid $(cat "$PID_FILE")) http://localhost:${API_PORT}/swagger-ui.html"
}

stop() {
  local quiet="${1:-}"
  local pid
  if ! pid=$(running_pid); then
    [[ "$quiet" == "--quiet" ]] || echo "api 가 실행 중이 아닙니다."
    return 0
  fi
  echo "api 종료 (pid $pid)..."
  kill "$pid"
  for _ in $(seq 1 30); do
    kill -0 "$pid" 2>/dev/null || { rm -f "$PID_FILE"; echo "api stopped"; return 0; }
    sleep 1
  done
  echo "30초 안에 끝나지 않아 강제 종료합니다." >&2
  kill -9 "$pid" 2>/dev/null || true
  rm -f "$PID_FILE"
}

status() {
  if pid=$(running_pid); then
    local health
    health=$(curl -s "$HEALTH_URL" 2>/dev/null || echo '응답 없음')
    echo "api              running   pid $pid  port $API_PORT  health $health"
  else
    echo "api              stopped"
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
