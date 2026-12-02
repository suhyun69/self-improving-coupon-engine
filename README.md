# self-improving-coupon-engine

운영 신호를 보고 스스로 결함을 찾고, 재현하고, 고치는 쿠폰 시스템입니다.

선착순 쿠폰 발급, 재고 차감, 이중 결제 방지는 푸는 방법이 어느 정도 정해져 있습니다. 어려운 쪽은 예상하지 못한 조합에서 터지는 결함을 찾아 고치는 일입니다. 이 저장소는 그 일을 사람이 아니라 루프가 하게 만드는 것을 목표로 합니다.

## 자가개선 루프

```text
        ┌──────────────────────────────────────────────────────────────┐
        │                                                              │
        ▼                                                              │
  ① 트래픽 생성 ──► ② 신호 수집 ──► ③ 판정 ──► ④ 재현 축소 ──► ⑤ 수정 ──► ⑥ 검증
  시뮬레이션/       traceId 로      결함인가,     최소 재현         코드 변경     같은 시나리오로
  재현 시나리오     로그·트레이스·   정상 거절인가  시나리오로 좁힘                다시 실행
                   메트릭 연결
```

루프가 돌려면 매 반복의 결과를 사람 없이 판정할 수 있어야 합니다. 그래서 프로젝트를 두 부분으로 나눴습니다.

| 단계 | 하는 일 | 상태 |
|---|---|---|
| 1부: 판정 신호 | 시스템이 자기 결함을 기계가 읽을 수 있는 신호로 남기게 한다 | 완료 |
| 2부: 개선 루프 | 그 신호를 기준으로 시뮬레이션을 돌리고 결함을 좁혀 고친다 | 계획 |

### 1부: 판정 신호 (완료)

루프의 ②, ③ 단계가 쓸 신호를 만들었습니다.

| 루프가 필요로 하는 것 | 구현 |
|---|---|
| 결함 난 요청을 원인 계층까지 따라가기 | 요청 하나의 모든 계층 호출, SQL, 트랜잭션 결과를 OpenTelemetry traceId 하나로 묶는다. 응답 헤더 `X-Transaction-Id` 로도 돌려준다 |
| 결함인지 정상 거절인지 판정하기 | 모든 오류를 책임 소재로 분류한다. `CLIENT`·`BUSINESS` 는 정상 거절, `CONCURRENCY`·`SYSTEM` 은 서버 결함 |
| 예외 없이 깨지는 정합성 잡기 | PG 승인 후 DB 가 롤백된 결제를 `SYSTEM/ORPHAN_PG_APPROVAL` 신호와 `app_payment_approvals_orphaned_total` 메트릭으로 남긴다 |
| 같은 조건에서 전후 비교하기 | `POST /internal/data-reset` 으로 매번 같은 초기 상태에서 시작한다 (로컬 전용) |
| 루프가 코드를 바꿔도 관측 유지 | 계층 추적 대상을 패키지 이름으로 고른다. 새 도메인을 같은 구조로 만들면 자동으로 추적된다 |

신호는 메트릭(Prometheus), 스팬 속성(Tempo), 로그(Loki) 세 곳에 같이 남고 traceId 로 서로 이어집니다.

대시보드의 취약점 재현 시나리오 10개를 로컬에서 실행해 신호를 검증했습니다. 10개 모두 재현됐습니다.

| 시나리오 | 응답 | 남은 신호 |
|---|---|---|
| 동시 이중 결제, 결제 · 취소 경합 | 409 | `SYSTEM/ORPHAN_PG_APPROVAL` |
| 같은 이메일 동시 가입, 같은 회원 동시 쿠폰 지급, 500 으로 새는 입력 | 500 | `SYSTEM/UNHANDLED_EXCEPTION` |
| 인기 상품 동시 주문, 선착순 쿠폰 동시 발급 | 409 | `CONCURRENCY/OPTIMISTIC_LOCK` |
| 결제 없이 재고 묶기 | 409 | `BUSINESS/INSUFFICIENT_STOCK` (정상 거절로 분류) |
| 무단 쿠폰 발행 → 0원 결제, 타인 정보 조회 · 명의 도용 | 2xx | 없음 |

동시 이중 결제는 클라이언트에게 409 로 보이지만 신호에서는 SYSTEM 결함으로 드러납니다. 반대로 권한 문제처럼 모든 요청이 성공하는 결함은 지금 신호로는 잡히지 않습니다.

### 2부: 개선 루프 (계획)

에이전트 기반 시뮬레이션으로 가상 시간 1년의 운영 트래픽을 흘리고, 1부의 신호와 새로 추가할 불변식 신호를 기준으로 결함을 재현·수정·검증하는 루프를 만듭니다.

## 구성

| 경로 | 내용 |
|---|---|
| [api/](api/) | 커머스 API (Spring Boot 3.5, Java 21, 헥사고날 아키텍처). 관측 대상이자 루프가 고칠 대상 |
| [infra/](infra/) | 로컬 관측 스택 (OTel Collector, Tempo, Loki, Prometheus, Grafana) |
| [dashboard/](dashboard/) | Next.js 대시보드: 요청을 정상·거절·오류로 나눠 보고, 호출 흐름을 재생하고, 시나리오를 실행 |
| [Makefile](Makefile) | 인프라, api, dashboard 를 함께 올리고 내리는 명령 |
| [scripts/](scripts/) | api·dashboard 프로세스 관리 (빌드, 백그라운드 실행, 종료, 상태, 로그) |

api 와 infra 는 서로의 파일을 참조하지 않고 환경 변수로만 연결됩니다.

| 연결 | 환경 변수 | 기본값 |
|---|---|---|
| api → OTel Collector | `OTEL_EXPORTER_OTLP_ENDPOINT` | `http://localhost:4318` |
| api → DB | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | 파일 기반 H2 (`api/data/api`) |
| dashboard → api / Tempo | `API_URL`, `TEMPO_URL` | `http://localhost:8080`, `http://localhost:3200` |

DB 스키마는 api 안의 Flyway 마이그레이션(`api/src/main/resources/db/migration/{vendor}`)이 만듭니다. DB 를 바꿀 때는 `DB_URL` 을 바꾸고 그 DB 용 마이그레이션을 추가합니다.

## 실행

Docker 와 JDK 21 이 필요합니다.

```bash
git clone https://github.com/suhyun69/self-improving-coupon-engine.git
cd self-improving-coupon-engine
make up      # 인프라 + api + dashboard 올리기. api는 최신 코드로 빌드해 띄우고 준비될 때까지 기다린다
```

```bash
make down    # dashboard + api + 인프라 내리기
```

| 주소 | 내용 |
|---|---|
| http://localhost:3001 | Dashboard: 요청 목록과 호출 흐름 재생, 정상 흐름·취약점 재현 시나리오 실행 |
| http://localhost:3000/d/api-call-trace | Grafana: 호출 하나의 트레이스·로그·SQL, 계층별 지표 (로그인 없음) |
| http://localhost:8080/swagger-ui.html | API 문서 |

대시보드 왼쪽에서 "취약점 재현" 시나리오를 실행하면 단계마다 결과가 쌓입니다. 기대값은 안전하게 동작했을 때의 결과라서, ✕ 가 나오면 취약점이 재현된 것입니다.

| 명령 | 하는 일 |
|---|---|
| `make up` / `make down` | 인프라 + api + dashboard 올리기 / 내리기 |
| `make restart` | 전부 내렸다 다시 올리기 |
| `make status` | 인프라 컨테이너와 api·dashboard 프로세스 상태 |
| `make logs` | api 로그 따라보기 (`.run/api.log`) |
| `make api-restart` | 코드를 고친 뒤 api 만 다시 빌드해 재시작 |
| `make api-up` / `make api-down` / `make api-status` | api 만 |
| `make infra-up` / `make infra-down` / `make infra-logs s=tempo` | 인프라만 |
| `make dashboard-up` / `make dashboard-down` / `make dashboard-logs` | dashboard 만 |
| `make api-run` | api 를 포그라운드로 실행 (내보내기 없음, Ctrl+C 로 종료) |
| `make test` | api 테스트 |
| `make clean` | 전부 내리고 api 빌드 산출물·로컬 H2 데이터·`.run` 삭제 |

api 와 dashboard 는 `scripts/api.sh`, `scripts/dashboard.sh` 가 관리합니다. pid 와 로그는 `.run/` 에 둡니다. 포트(8080, 3001)를 다른 프로세스가 쓰고 있으면 띄우지 않고 알려 줍니다.

## api

[springboot-hexagonal-template](https://github.com/suhyun69/springboot-hexagonal-template) 을 바탕으로 만든 커머스 API 입니다. member, product, coupon, order, payment 다섯 도메인으로 아래 흐름을 구현했습니다.

```
회원가입 → 상품 등록 → 쿠폰 발행 → 쿠폰 지급 → 주문 → 결제
```

쿠폰 쪽에서 현재 지원하는 기능은 다음과 같습니다.

- 정액(`FIXED`)·정률(`RATE`) 할인, 정률 할인의 최대 할인액 상한
- 발행 수량, 유효 기간, 최소 주문 금액 제한
- 회원당 같은 쿠폰 한 장 지급, 주문 시 사용하고 주문 취소 시 복구

계층 의존 규칙과 트랜잭션 경계는 ArchUnit 테스트가 강제합니다. 루프가 코드를 고쳐도 구조가 무너지면 빌드가 실패합니다.

- API 목록, 커머스 규칙, DB·스키마, 호출 추적: [api/README.md](api/README.md)
- 패키지 구조, 의존 규칙, 트랜잭션 경계, 호출 추적 구조: [api/architecture.md](api/architecture.md)
- 대시보드 구조와 트레이스 재생 방식: [dashboard/README.md](dashboard/README.md)

