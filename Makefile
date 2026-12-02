# 작업 공간 실행 명령. `make` 또는 `make help` 로 목록을 본다.
#
#   make up     인프라(관측 스택), api, dashboard 를 함께 올린다. api 는 최신 코드로 다시 빌드해 띄운다
#   make down   dashboard, api, 인프라를 함께 내린다
#
# 구성
#   infra/      docker compose 로 띄우는 인프라 (OTel Collector, Tempo, Loki, Prometheus, Grafana)
#   api/        Spring Boot 앱. 인프라와는 환경 변수(OTLP 엔드포인트, DB URL)로만 연결된다
#   dashboard/  Next.js 호출 그래프 대시보드. api(호출 그래프)와 Tempo(트레이스)를 읽는다
#   scripts/    api·dashboard 프로세스 관리 (pid·로그는 .run/)

COMPOSE := docker compose -f infra/docker-compose.yml
GRAFANA_URL := http://localhost:3000/d/api-call-trace
DASHBOARD_URL := http://localhost:3001

# api 가 인프라를 찾는 주소. 다른 Collector 를 쓰려면: make up OTLP_ENDPOINT=http://host:4318
OTLP_ENDPOINT ?= http://localhost:4318
export OTEL_EXPORTER_OTLP_ENDPOINT := $(OTLP_ENDPOINT)

.DEFAULT_GOAL := help
.PHONY: help up down restart status logs \
        infra-up infra-down infra-restart infra-status infra-logs \
        api-up api-down api-restart api-status api-logs api-run \
        dashboard-up dashboard-down dashboard-restart dashboard-status dashboard-logs test clean

help: ## 명령 목록
	@grep -E '^[a-zA-Z_-]+:.*?## ' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*?## "}; {printf "  make %-18s %s\n", $$1, $$2}'

# ---------------------------------------------------------------- 전체

up: infra-up api-restart dashboard-up ## 인프라 + api + dashboard 올리기 (api 는 최신 코드로 다시 빌드)
	@echo ""
	@echo "  Dashboard  $(DASHBOARD_URL)"
	@echo "  API        http://localhost:8080/swagger-ui.html"
	@echo "  Grafana    $(GRAFANA_URL)"
	@echo "  로그       make logs / make dashboard-logs   상태  make status   내리기  make down"

down: dashboard-down api-down infra-down ## dashboard + api + 인프라 내리기 (저장된 트레이스·로그·메트릭도 사라진다)

restart: down up ## 전부 내렸다 다시 올리기

status: infra-status api-status dashboard-status ## 전체 상태

logs: api-logs ## api 로그 따라보기 (인프라 로그는 make infra-logs s=tempo)

# ---------------------------------------------------------------- 인프라

infra-up: ## 인프라만 올리고 준비될 때까지 기다린다
	@$(COMPOSE) up -d
	@echo "인프라 준비 대기..."
	@bash infra/wait-for-stack.sh

infra-down: ## 인프라만 내리기
	@$(COMPOSE) down

infra-restart: ## 인프라 설정 파일을 고친 뒤 다시 띄운다
	@$(COMPOSE) up -d --force-recreate
	@bash infra/wait-for-stack.sh

infra-status: ## 인프라 상태
	@$(COMPOSE) ps --format 'table {{.Service}}\t{{.State}}\t{{.Status}}'

infra-logs: ## 인프라 로그 따라보기 (예: make infra-logs s=tempo)
	@$(COMPOSE) logs -f $(s)

# ---------------------------------------------------------------- api

api-up: ## api 만 올리기 (이미 떠 있으면 그대로 둔다)
	@bash scripts/api.sh start

api-down: ## api 만 내리기
	@bash scripts/api.sh stop

api-restart: ## api 를 다시 빌드해 재시작
	@bash scripts/api.sh restart

api-status: ## api 상태
	@bash scripts/api.sh status

api-logs: ## api 로그 따라보기
	@bash scripts/api.sh logs

api-run: ## api 를 포그라운드로 실행 (내보내기 없음, 콘솔 로그만. Ctrl+C 로 종료)
	cd api && ./gradlew bootRun

# ---------------------------------------------------------------- dashboard

dashboard-up: ## dashboard 만 올리기 (개발 서버라 코드 변경은 바로 반영된다)
	@bash scripts/dashboard.sh start

dashboard-down: ## dashboard 만 내리기
	@bash scripts/dashboard.sh stop

dashboard-restart: ## dashboard 재시작
	@bash scripts/dashboard.sh restart

dashboard-status: ## dashboard 상태
	@bash scripts/dashboard.sh status

dashboard-logs: ## dashboard 로그 따라보기
	@bash scripts/dashboard.sh logs

test: ## api 테스트
	cd api && ./gradlew test

clean: down ## 전부 내리고 api 빌드 산출물·로컬 H2 데이터(api/data)·.run 삭제
	cd api && ./gradlew clean
	rm -rf api/data .run
