# self-improving-coupon-engine

쿠폰 엔진 백엔드 저장소입니다. 기존 `auto_logging` 작업 공간(v1~v4)의 커머스 API와 로컬 관측 인프라를 출발점으로 가져왔습니다. 앱과 인프라를 폴더로 나누고, 루트의 `Makefile`로 함께 띄웁니다.

## 구성

| 경로 | 내용 |
|---|---|
| [api/](api/) | 커머스 API (Spring Boot 3.5, Java 21, 헥사고날 아키텍처) |
| [infra/](infra/) | 로컬 인프라: 관측 스택 (OTel Collector, Tempo, Loki, Prometheus, Grafana) |
| [dashboard/](dashboard/) | Next.js 호출 그래프 대시보드: 빈 그래프와 요청 하나의 호출 흐름 재생 |
| [Makefile](Makefile) | 인프라와 api를 함께 올리고 내리는 명령 |
| [scripts/](scripts/) | api·dashboard 프로세스 관리 (빌드, 백그라운드 실행, 종료, 상태, 로그) |

api와 infra는 서로의 파일을 참조하지 않습니다. 둘은 환경 변수로만 연결됩니다.

| 연결 | 환경 변수 | 기본값 |
|---|---|---|
| api → OTel Collector | `OTEL_EXPORTER_OTLP_ENDPOINT` | `http://localhost:4318` |
| api → DB | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | 파일 기반 H2 (`api/data/api`) |
| dashboard → api / Tempo | `API_URL`, `TEMPO_URL` | `http://localhost:8080`, `http://localhost:3200` |

DB 스키마는 api 안의 Flyway 마이그레이션(`api/src/main/resources/db/migration/{vendor}`)이 만듭니다. DB를 바꿀 때는 `DB_URL`을 바꾸고 그 DB용 마이그레이션을 추가합니다.

## 실행

Docker와 JDK 21이 필요합니다.

```bash
git clone https://github.com/suhyun69/self-improving-coupon-engine.git
cd self-improving-coupon-engine
make up      # 인프라 + api + dashboard 올리기. api는 최신 코드로 빌드해 띄우고 준비될 때까지 기다린다
```

```bash
make down    # dashboard + api + 인프라 내리기
```

| 명령 | 하는 일 |
|---|---|
| `make up` / `make down` | 인프라 + api + dashboard 올리기 / 내리기 |
| `make restart` | 전부 내렸다 다시 올리기 |
| `make status` | 인프라 컨테이너와 api 프로세스 상태 |
| `make logs` | api 로그 따라보기 (`.run/api.log`) |
| `make api-restart` | 코드를 고친 뒤 api만 다시 빌드해 재시작 |
| `make api-up` / `make api-down` / `make api-status` | api만 |
| `make infra-up` / `make infra-down` / `make infra-logs s=tempo` | 인프라만 |
| `make dashboard-up` / `make dashboard-down` / `make dashboard-logs` | dashboard만 |
| `make api-run` | api를 포그라운드로 실행 (내보내기 없음, Ctrl+C로 종료) |
| `make test` | api 테스트 |
| `make clean` | 전부 내리고 api 빌드 산출물·로컬 H2 데이터·`.run` 삭제 |

api와 dashboard는 `scripts/api.sh`, `scripts/dashboard.sh`가 관리합니다. pid와 로그는 `.run/`에 둡니다. 포트(8080, 3001)를 다른 프로세스가 쓰고 있으면 띄우지 않고 알려 줍니다.

| 주소 | 내용 |
|---|---|
| http://localhost:8080/swagger-ui.html | API 문서 |
| http://localhost:3000/d/api-call-trace | Grafana: 호출 하나의 영향 분석 (로그인 없음) |
| http://localhost:3001 | Dashboard: 빈 호출 그래프, 요청 하나의 흐름 재생 |

## api

[springboot-hexagonal-template](https://github.com/suhyun69/springboot-hexagonal-template)을 바탕으로 만든 커머스 API입니다. member, product, coupon, order, payment 다섯 도메인으로 아래 흐름을 구현했습니다.

```
회원가입 → 상품 등록 → 쿠폰 발행 → 쿠폰 지급 → 주문 → 결제
```

쿠폰 쪽에서 현재 지원하는 기능은 다음과 같습니다.

- 정액(`FIXED`)·정률(`RATE`) 할인, 정률 할인의 최대 할인액 상한
- 발행 수량, 유효 기간, 최소 주문 금액 제한
- 회원당 같은 쿠폰 한 장 지급, 주문 시 사용하고 주문 취소 시 복구

요청 하나가 거친 모든 계층(filter → controller → usecase → service → adapter → SQL)을 transaction id(OpenTelemetry traceId)로 추적합니다.

- API 목록, 커머스 규칙, DB·스키마, 호출 추적: [api/README.md](api/README.md)
- 패키지 구조, 의존 규칙, 트랜잭션 경계, 호출 추적 구조: [api/architecture.md](api/architecture.md)
- 대시보드 구조와 트레이스 재생 방식: [dashboard/README.md](dashboard/README.md)
