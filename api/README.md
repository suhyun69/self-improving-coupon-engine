# api

`springboot-hexagonal-template`을 바탕으로 만든 커머스 API입니다. 회원가입 → 상품 등록 → 쿠폰 발행 → 쿠폰 지급 → 주문 → 결제까지 기본 흐름을 다섯 도메인(member, product, coupon, order, payment)으로 구현했습니다.

템플릿의 구조 규칙은 그대로 지킵니다. 도메인 서비스끼리는 서로 부르지 않고, 트랜잭션은 유스케이스에서 열며, 경계마다 전용 DTO를 씁니다. 이 규칙은 [ArchUnit](https://www.archunit.org/) 테스트가 강제하므로 어기면 빌드가 실패합니다. 구조와 설계 근거는 [architecture.md](architecture.md)에 있습니다.

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| 언어 | Java 21 (Gradle toolchain) |
| 프레임워크 | Spring Boot 3.5.16 (Web, Validation, Data JPA) |
| 비밀번호 | spring-security-crypto (BCrypt만 사용, Spring Security 전체는 쓰지 않음) |
| 데이터베이스 | H2 (개발: 파일 기반 `./data/api`, 테스트: 인메모리) |
| API 문서 | springdoc-openapi 2.8.17 |
| 테스트 | JUnit 5, Mockito, ArchUnit 1.5.1 |

## 시작하기

```bash
./gradlew bootRun
```

| 주소 | 내용 |
|---|---|
| http://localhost:8080/swagger-ui.html | Swagger UI (태그가 1 → 5 순서로 흐름을 따라감) |
| http://localhost:8080/v3/api-docs | OpenAPI 스펙 |
| http://localhost:8080/h2-console | H2 콘솔 (`jdbc:h2:file:./data/api;AUTO_SERVER=TRUE`, 사용자 `sa`) |

## DB 와 스키마

| 환경 변수 | 기본값 | 뜻 |
|---|---|---|
| `DB_URL` | `jdbc:h2:file:./data/api;AUTO_SERVER=TRUE` | JDBC URL. 드라이버는 URL 로 자동 선택 |
| `DB_USERNAME` / `DB_PASSWORD` | `sa` / (빈 값) | |
| `DB_NAME` | `h2` | 트레이스·서비스 그래프의 DB 노드 이름 |

스키마는 **Flyway 마이그레이션**이 만들고, Hibernate 는 엔티티가 그 스키마와 맞는지 **검증만** 합니다(`ddl-auto: validate`). 맞지 않으면 기동이 실패합니다.

- 마이그레이션: `src/main/resources/db/migration/{vendor}/` (지금은 `h2/V1__init_schema.sql`)
- 스키마를 바꿀 때는 기존 파일을 고치지 않고 `V2__설명.sql` 을 추가합니다.
- 테스트도 같은 마이그레이션으로 스키마를 만들므로, 엔티티와 마이그레이션이 어긋나면 테스트가 실패합니다.

## 커머스 흐름

```
1. 회원가입      POST /api/members
2. 상품 등록     POST /api/products
3. 쿠폰 발행     POST /api/coupons                     쿠폰 정책(할인 방식·수량·기간)
4. 쿠폰 지급     POST /api/coupons/{couponId}/issues   회원에게 한 장 → issuedCouponId
5. 주문          POST /api/orders                      재고 차감 + 쿠폰 사용, 상태 PENDING_PAYMENT
6. 결제          POST /api/payments                    PG 승인 → 결제 APPROVED, 주문 PAID
```

### 상태 전이

```
주문   PENDING_PAYMENT ──결제 승인──► PAID
              └────────취소────────► CANCELLED   (재고·쿠폰 복구)

결제   READY ──PG 승인──► APPROVED
         └────PG 거절──► FAILED      (주문은 PENDING_PAYMENT 로 남아 재결제 가능)

지급 쿠폰  ISSUED ──주문──► USED ──주문 취소──► ISSUED
상품       ON_SALE ◄──재고 0 / 재입고──► SOLD_OUT
```

### 정해 둔 규칙

- **재고와 쿠폰은 주문할 때 잡습니다.** 결제는 주문을 확정하기만 합니다. 결제 전에 취소하면 재고와 쿠폰을 되돌립니다.
- **주문 중 어디서든 실패하면 전부 롤백됩니다.** 예를 들어 재고를 차감한 뒤 쿠폰 검증에서 실패하면 재고 차감도 취소됩니다.
- **쿠폰은 회원당 같은 쿠폰 한 장**까지 지급합니다. 사용할 때 소유자, 사용 여부, 유효 기간(`validFrom` 포함, `validUntil` 미포함), 최소 주문 금액을 확인합니다.
- **할인 계산:** 정액(`FIXED`)은 그 금액을, 정률(`RATE`)은 %를 빼고 `maxDiscountAmount`로 상한을 둡니다. 할인액은 주문 금액을 넘지 않습니다.
- **주문에는 상품명과 단가를 복사해 둡니다(스냅샷).** 이후 상품 가격이 바뀌어도 주문 금액은 그대로입니다.
- **PG 거절은 오류가 아닙니다.** `201` 응답에 `status=FAILED`와 `failureReason`을 담아 돌려줍니다.
- **가짜 PG**(`FakePaymentGatewayAdapter`)는 바로 승인하고, 5,000,000원을 넘는 결제는 "한도 초과"로 거절합니다.
- **동시성:** 상품, 쿠폰, 지급 쿠폰, 주문 테이블에 `@Version`(낙관적 락)을 걸었습니다. 충돌하면 `409`를 돌려줍니다.

## API

| 메서드 | 경로 | 설명 | 성공 |
|---|---|---|---|
| `POST` | `/api/members` | 회원가입 | `201` |
| `GET` | `/api/members/{id}` | 회원 조회 | `200` |
| `GET` | `/api/members/{memberId}/coupons` | 지급받은 쿠폰 목록 | `200` |
| `POST` | `/api/products` | 상품 등록 | `201` |
| `GET` | `/api/products` | 상품 목록 (`page`, `size`) | `200` |
| `GET` | `/api/products/{id}` | 상품 조회 | `200` |
| `POST` | `/api/coupons` | 쿠폰 발행 | `201` |
| `GET` | `/api/coupons/{id}` | 쿠폰 조회 | `200` |
| `POST` | `/api/coupons/{couponId}/issues` | 쿠폰 지급 `{memberId}` | `201` |
| `POST` | `/api/orders` | 주문 | `201` |
| `GET` | `/api/orders/{id}` | 주문 조회 | `200` |
| `POST` | `/api/orders/{id}/cancel` | 결제 전 주문 취소 | `200` |
| `POST` | `/api/payments` | 결제 `{orderId, method}` | `201` |
| `GET` | `/api/payments/{id}` | 결제 조회 | `200` |

오류는 `400`(입력 검증), `404`(없음), `409`(재고 부족, 쿠폰 사용 불가, 상태 충돌, 중복 가입)로 나뉘며 응답 형식은 모두 같습니다.

### 따라 해 보기

```bash
curl -s -X POST localhost:8080/api/members -H 'Content-Type: application/json' \
  -d '{"email":"buyer@example.com","password":"password123","name":"구매자"}'
```

```bash
curl -s -X POST localhost:8080/api/products -H 'Content-Type: application/json' \
  -d '{"name":"무선 키보드","price":50000,"stock":10}'
```

```bash
curl -s -X POST localhost:8080/api/coupons -H 'Content-Type: application/json' \
  -d '{"name":"10% 할인","discountType":"RATE","discountValue":10,"maxDiscountAmount":5000,"minOrderAmount":10000,"totalQuantity":100,"validFrom":"2026-01-01T00:00:00Z","validUntil":"2027-12-31T00:00:00Z"}'
```

```bash
curl -s -X POST localhost:8080/api/coupons/1/issues -H 'Content-Type: application/json' -d '{"memberId":1}'
```

```bash
curl -s -X POST localhost:8080/api/orders -H 'Content-Type: application/json' \
  -d '{"memberId":1,"items":[{"productId":1,"quantity":2}],"issuedCouponId":1}'
```

```bash
curl -s -X POST localhost:8080/api/payments -H 'Content-Type: application/json' -d '{"orderId":1,"method":"CARD"}'
```

## 호출 추적 (transaction id)

요청 하나가 거치는 모든 지점이 **같은 transaction id** 로 로그를 남깁니다. transaction id 는 OpenTelemetry 의 **traceId** 를 그대로 씁니다.

- 응답 헤더 `X-Transaction-Id` 와 에러 본문의 `traceId` 로 클라이언트에게 돌려줍니다.
- 요청에 W3C `traceparent` 헤더가 있으면 그 traceId 를 이어받습니다. 다른 서비스에서 들어온 호출도 한 trace 로 이어집니다.
- 호출마다 스팬(spanId)도 하나씩 생깁니다. `otel` 프로필로 실행하면 Tempo·Loki·Prometheus 로 내보내 Grafana 에서 봅니다.

```
[traceId-spanId] call-trace.http        → [filter] POST /api/orders
                 call-trace.interceptor → [interceptor] pattern=/api/orders handler=OrderController.place
                 call-trace.layer       → [controller] OrderController.place(request=...)
                 call-trace.layer         → [usecase] PlaceOrderUseCaseImpl.place(request=...)
                 call-trace.tx            ┌ [tx] begin PlaceOrderUseCaseImpl.place
                 call-trace.layer           → [service] ProductService.decreaseStock(productId=1, quantity=2)
                 call-trace.layer             → [adapter] ProductPersistenceAdapter.findById(id=1) port=ProductRepositoryPort
                 call-trace.sql             · [sql] 0ms select ... from product where id=? params=[(1)]
                 call-trace.layer           ✕ [service] CouponService.calculateDiscount 1ms error=CouponUnavailableException: ...
                 call-trace.tx            └ [tx] rollback PlaceOrderUseCaseImpl.place
                 call-trace.http        ← [filter] POST /api/orders status=409 11ms
```

특정 호출만 보려면 traceId 로 걸러 냅니다.

```bash
./gradlew bootRun | grep 4bf92f3577b34da6a3ce929d0e0e4736
```

| 설정 | 기본값 | 뜻 |
|---|---|---|
| `app.call-trace.enabled` | `true` | 계층별 호출 로그·스팬 |
| `app.call-trace.log-args` / `log-result` | `true` | 인자·반환 값 기록 (비밀번호 등은 가림) |
| `app.call-trace.max-value-length` | `300` | 값 하나당 최대 길이 |
| `jdbc.datasource-proxy.slow-query.threshold` | `300` | 이 시간(ms)을 넘는 쿼리에 `SLOW` 표시 |
| 프로필 `json` | 꺼짐 | JSON(logstash) 콘솔 로그. traceId, spanId 가 필드로 들어감 |
| 프로필 `otel` | 꺼짐 | 트레이스·로그·메트릭을 OTLP 로 내보냄 (`OTEL_EXPORTER_OTLP_ENDPOINT`, 기본 `http://localhost:4318`) |

### Grafana 로 보기 (OpenTelemetry)

관측 스택(OTel Collector, Tempo, Loki, Prometheus, Grafana)은 api 밖의 [`../infra`](../infra/) 에 있습니다. **작업 공간 루트**에서 한 번에 띄웁니다. Docker 가 필요합니다.

```bash
cd ..
make up
```

인프라를 띄우고 다섯 컴포넌트가 준비되면 api 를 빌드해 `otel` 프로필로 백그라운드 실행합니다. `make down` 은 api 와 인프라를 함께 내립니다. 코드를 고친 뒤에는 `make api-restart`, 로그는 `make logs` 입니다. 명령 전체는 루트에서 `make` 로 봅니다.

Grafana http://localhost:3000/d/api-call-trace (로그인 없음)

- 요청 목록에서 Trace ID 를 누르면 그 호출의 스팬 트리, 모든 로그, SQL, 트랜잭션이 한 화면에 나옵니다.
- 응답 헤더 `X-Transaction-Id` 값을 상단 `traceId` 칸에 넣어도 됩니다.
- `class`/`method` 칸에 `ProductService` / `decreaseStock` 을 넣으면 재고를 차감한 모든 호출이 나옵니다.

api 는 인프라 파일을 모르고 환경 변수로만 연결됩니다. 이 폴더만으로도 실행할 수 있습니다.

```bash
OTEL_EXPORTER_OTLP_ENDPOINT=http://localhost:4318 ./gradlew bootRun --args='--spring.profiles.active=otel'
```

### 호출 그래프 대시보드

`GET /internal/call-graph` 는 실행 중인 빈, 주입 관계, 엔드포인트를 그래프로 돌려줍니다. 작업 공간의 [`../dashboard`](../dashboard/) 가 이것을 그리고, 엔드포인트를 호출하면 Tempo 트레이스로 호출 흐름을 재생합니다(http://localhost:3001). 외부 시스템을 부르는 어댑터에는 `@ExternalSystem("이름")` 을 붙이면 그래프에 외부 노드로 나옵니다.

자세한 구조는 [architecture.md의 14장](architecture.md#14-호출-추적)에 있습니다.

## 프로젝트 구조

```
src/main/java/com/example/api
├── controller/{member,product,coupon,order,payment}/   웹 계층 (+ dto/)
├── usecase/{member,product,coupon,order,payment}/      유스케이스 인터페이스 (+ dto/, impl/)
├── member/  product/  coupon/  order/  payment/        도메인 (domain / application / adapter)
├── common/                                             예외, 페이지, 웹, 호출 추적(logging) 공통 기반
└── config/                                             Clock 빈, OpenAPI 설정
```

## 테스트

```bash
./gradlew test
```

19개 클래스, 82건입니다. 구성은 [architecture.md의 10장](architecture.md#10-테스트-전략)에 있습니다.

## 아직 하지 않은 것

인증/인가(`memberId`를 요청 본문으로 받음), 환불과 결제 후 취소, 실제 PG 연동, 결제 대기 주문 자동 만료.
