#!/usr/bin/env bash
# 관측 스택의 각 컴포넌트가 요청을 받을 수 있을 때까지 기다린다.
# 앱을 먼저 띄우면 처음 몇 초의 트레이스·로그가 Collector 에 닿지 못하고 버려지기 때문이다.
set -euo pipefail

TIMEOUT_SECONDS="${TIMEOUT_SECONDS:-120}"

# 이름 | 확인 URL | 준비됐다고 볼 HTTP 상태 코드(정규식)
CHECKS=(
  "otel-collector|http://localhost:4318/v1/traces|^(200|400|405|415)$"
  "tempo|http://localhost:3200/ready|^200$"
  "loki|http://localhost:3100/ready|^200$"
  "prometheus|http://localhost:9090/-/ready|^200$"
  "grafana|http://localhost:3000/api/health|^200$"
)

deadline=$(( $(date +%s) + TIMEOUT_SECONDS ))
for check in "${CHECKS[@]}"; do
  IFS='|' read -r name url expected <<< "$check"
  printf '  %-15s ' "$name"
  while true; do
    code=$(curl -s -o /dev/null -w '%{http_code}' "$url" || true)
    if [[ "$code" =~ $expected ]]; then
      echo "ready"
      break
    fi
    if (( $(date +%s) >= deadline )); then
      echo "시간 초과 (마지막 응답 ${code:-없음})"
      echo "  로그 확인: make infra-logs s=$name" >&2
      exit 1
    fi
    sleep 2
  done
done
