# Architecture

이 프로젝트의 구조와 규칙을 설명한다. `springboot-hexagonal-template`의 규칙을 그대로 따르고, 도메인이 다섯 개로 늘면서 바뀐 점(패키지 분리, 규칙 추가)을 반영했다. 새 기능이나 도메인을 추가할 때는 이 문서를 따른다.

- **기술 스택** — Spring Boot 3.5.16 / Java 21 / Gradle 9.2.1
- **저장소** — H2. 개발은 파일 기반(`./data/api`), 테스트는 인메모리
- **API 문서** — `http://localhost:8080/swagger-ui.html`
- **빌드** — `./gradlew build`, **실행** — `./gradlew bootRun`

---

## 1. 한눈에 보기

요청은 네 겹의 경계를 지난다. **경계마다 전용 타입이 있고, 한 계층의 타입이 다음 경계를 그대로 넘지 않는다.**

```
PlaceOrderWebRequest → PlaceOrderAppRequest → Order(도메인) → OrderAppResponse → OrderWebResponse
     (웹 입력)            (유스케이스 입력)                       (유스케이스 출력)      (웹 출력)
```

```
controller/order/OrderController
        │ PlaceOrderUseCase (인터페이스)
        ▼
usecase/order/impl/PlaceOrderUseCaseImpl        ★ 트랜잭션 경계, 도메인 간 조율
        │
        ├─► MemberService   ─► MemberRepositoryPort  ◄─ member/adapter/out/persistence
        ├─► ProductService  ─► ProductRepositoryPort ◄─ product/adapter/out/persistence
        ├─► CouponService   ─► CouponRepositoryPort  ◄─ coupon/adapter/out/persistence
        └─► OrderService    ─► OrderRepositoryPort   ◄─ order/adapter/out/persistence
```

---

## 2. 패키지 구조

```
com.example.api
├── ApiApplication.java
│
├── controller/                        ← 웹 계층 (인바운드 어댑터)
│   ├── HelloController.java           헬스체크 (규칙 예외)
│   ├── dto/                           PageWebResponse, ErrorWebResponse(문서용)
│   ├── member/   MemberController + dto/
│   ├── product/  ProductController + dto/
│   ├── coupon/   CouponController + dto/
│   ├── order/    OrderController + dto/
│   └── payment/  PaymentController + dto/
│
├── usecase/                           ← 유스케이스 계층 (도메인별로 나눔)
│   ├── member/   SignUpUseCase, ReadMemberUseCase            + dto/, impl/
│   ├── product/  RegisterProductUseCase, ReadProductUseCase  + dto/, impl/
│   ├── coupon/   CreateCouponUseCase(발행), IssueCouponUseCase(지급), ReadCouponUseCase
│   ├── order/    PlaceOrderUseCase, CancelOrderUseCase, ReadOrderUseCase
│   └── payment/  PayOrderUseCase, ReadPaymentUseCase
│
├── member/                            ← 도메인 (헥사고날)
│   ├── domain/            Member, MemberNotFoundException, DuplicateEmailException
│   ├── application/       MemberService
│   │   └── port/out/      MemberRepositoryPort, PasswordEncoderPort
│   └── adapter/out/
│       ├── persistence/   JPA 구현
│       └── crypto/        BCryptPasswordEncoderAdapter
├── product/               Product, ProductStatus, InsufficientStockException …
├── coupon/                Coupon(정책), IssuedCoupon(지급된 한 장), DiscountType …
├── order/                 Order, OrderLine(스냅샷), OrderStatus …
├── payment/
│   ├── domain/            Payment, PaymentApproval, PaymentMethod, PaymentStatus …
│   ├── application/port/out/  PaymentRepositoryPort, PaymentGatewayPort
│   └── adapter/out/
│       ├── persistence/
│       └── pg/            FakePaymentGatewayAdapter
│
├── common/                            ← 도메인을 참조하지 않는 공통 기반
│   ├── exception/         BusinessException, ErrorCode, NotFound/InvalidInput/ConflictException
│   ├── page/              PageQuery, PageResult
│   ├── web/               GlobalExceptionHandler, ErrorResponse(traceId 포함)
│   └── logging/           호출 추적: 필터, 인터셉터, 계층 AOP, SQL·트랜잭션 리스너 (14장)
│
└── config/                AppConfig(Clock), OpenApiConfig, CallTraceConfig
```

**유스케이스는 "주도하는 도메인" 패키지에 둔다.** `PlaceOrderUseCase`는 네 도메인을 부르지만 주문을 만드는 일이라 `usecase/order/`에 있다. 쿠폰 지급은 회원 확인이 끼어도 `usecase/coupon/`이다.

---

## 3. 각 계층의 책임

### controller/ — 웹 계층

HTTP를 유스케이스 호출로 번역하는 일만 한다. Bean Validation, 상태 코드, `Location` 헤더를 정하고 WebRequest ↔ AppRequest/AppResponse를 변환한다. 업무 판단, 트랜잭션, 도메인 모델 사용은 하지 않는다.

**웹 계층은 도메인 enum도 모른다.** `discountType`, `method`는 `@Pattern`으로 검사한 문자열로 받고, 유스케이스 구현체가 `DiscountType`/`PaymentMethod`로 바꾼다. Swagger에는 `allowableValues`로 선택지를 보여 준다.

### usecase/ — 유스케이스 계층

인터페이스는 "무엇을 할 수 있는가"를 드러내고, 구현체는 흐름을 조율한다. **트랜잭션 경계와 도메인 간 조율은 여기에만 있다.** `usecase/*/impl/`만 읽으면 도메인끼리 무엇이 무엇을 부르는지 알 수 있다.

| 유스케이스 | 조율하는 서비스 | 흐름 |
|---|---|---|
| `SignUpUseCase` | Member | 비밀번호 규칙 → 중복 확인 → 인코딩 → 저장 |
| `RegisterProductUseCase` | Product | 저장 |
| `CreateCouponUseCase` | Coupon | 쿠폰 정책 생성 |
| `IssueCouponUseCase` | Member, Coupon | 회원 확인 → 발급 수량 증가 → `IssuedCoupon` 저장 |
| `PlaceOrderUseCase` | Member, Product, Coupon, Order | 회원 확인 → 상품 id 순으로 재고 차감 → 할인액 계산 → 주문 저장 → 쿠폰 사용 |
| `CancelOrderUseCase` | Order, Product, Coupon | 주문 취소 → 재고 복구 → 쿠폰 복구 |
| `PayOrderUseCase` | Order, Payment | 결제 가능 확인 → 결제·PG 승인 → 승인되면 주문 PAID |

### 도메인 (member / product / coupon / order / payment)

- `domain/` — 프레임워크 의존이 없다. 불변식은 생성자와 상태 변경 메서드에서 스스로 검사한다.
- `application/*Service` — 자기 도메인의 동작만 한다. `Propagation.MANDATORY`라 트랜잭션을 열지 않고, 다른 도메인 서비스를 부르지 않는다.
- `application/port/out` — 애플리케이션이 정의하고 어댑터가 구현한다.
- `adapter/out/*` — 포트 구현. 저장소(JPA), 암호화(BCrypt), 외부 연동(PG).

**도메인끼리는 식별자(`Long`)로만 참조한다.** `Order`는 `Member`가 아니라 `memberId`를 갖는다. `Order`는 쿠폰 규칙도 모른다. 할인액은 유스케이스가 `CouponService`에서 계산해 숫자로 넘긴다.

### common/ — 공통 기반

개별 도메인을 참조하지 않는다.

---

## 4. 네이밍 규칙

| 경계 | 접미사 | 위치 | 예시 |
|---|---|---|---|
| 웹 입력 | `~WebRequest` | `controller/{도메인}/dto` | `PlaceOrderWebRequest` |
| 웹 출력 | `~WebResponse` | `controller/{도메인}/dto`, `controller/dto` | `OrderWebResponse` |
| 유스케이스 입력 | `~AppRequest` | `usecase/{도메인}/dto` | `PlaceOrderAppRequest` |
| 유스케이스 출력 | `~AppResponse` | `usecase/{도메인}/dto` | `OrderAppResponse` |
| 유스케이스 | `~UseCase` / `~UseCaseImpl` | `usecase/{도메인}`, `usecase/{도메인}/impl` | `PlaceOrderUseCase` |
| 아웃바운드 포트 | `~Port` (인터페이스) | `*/application/port/out` | `PaymentGatewayPort` |
| 아웃바운드 어댑터 | `~Adapter` | `*/adapter/out/*` | `FakePaymentGatewayAdapter` |

DTO는 모두 `record`다. **중첩 record도 같은 규칙을 따른다** (`PlaceOrderWebRequest.OrderItemWebRequest`, `OrderAppResponse.OrderLineAppResponse`). 포트가 주고받는 값 객체(`PaymentApproval`)는 `port.out`에 둘 수 없으므로(그 패키지는 인터페이스만) 도메인에 둔다.

**예외 두 가지.** `HelloController`는 `Map`을 그대로 반환한다. 식별자 하나만 받는 `readById(Long)`, `cancel(Long)`은 `~AppRequest`로 감싸지 않는다.

---

## 5. 의존 규칙

```
controller ──► usecase ──► */application ──► */domain
                                 ▲
                                 │ (포트 구현, 의존성 역전)
                         */adapter/out/*

common ◄── 누구나 참조 가능 / common 은 아무 도메인도 참조하지 않음
```

### 규칙은 테스트가 강제한다

`ArchitectureTest`가 컴파일된 클래스의 의존 그래프를 검사한다.

| # | 규칙 | 뜻 |
|---|---|---|
| 1 | `계층_의존_방향` | 컨트롤러→유스케이스→도메인서비스 방향으로만 |
| 2 | `도메인은_프레임워크를_모른다` | `..domain..`에 jakarta/spring/hibernate 없음 |
| 3 | `도메인서비스는_JPA를_모른다` | `..application..`에 영속성 기술 없음 |
| 4 | `컨트롤러는_도메인모델을_모른다` | 웹 계층은 `~AppResponse`까지만 (enum 포함) |
| 5 | `common은_도메인을_모른다` | |
| 6 | `컨트롤러는_유스케이스_구현체를_모른다` | `usecase..impl..` 금지 |
| 7 | `도메인모델은_다른_도메인을_모른다` | **추가.** 도메인끼리는 식별자로만 |
| 8 | `도메인서비스는_다른_도메인을_모른다` | 6장 규칙 1 |
| 9–13 | `*_네이밍` | 4장 |
| 14 | `유스케이스는_도메인별_패키지에_있다` | **추가.** 평평한 `usecase/`, `usecase/dto`, `usecase/impl` 금지 |
| 15 | `도메인서비스는_트랜잭션을_열지_않는다` | `MANDATORY` |
| 16 | `유스케이스_구현체는_트랜잭션_경계다` | `@Transactional` |

**템플릿에서 바꾼 점.** 패키지를 도메인별로 나누면서 패턴을 `usecase` → `usecase.*`, `usecase.impl..` → `usecase.*.impl..`로 바꿨다. 그대로 두면 새 클래스가 규칙에서 조용히 빠진다. 7·14번은 새로 넣었다.

---

## 6. 도메인 간 협력과 트랜잭션

### 규칙 1 — 도메인 서비스끼리 직접 호출하지 않는다

`OrderService`는 `ProductService`나 `CouponService`를 주입받지 않는다. 주문에 필요한 재고 차감과 쿠폰 사용은 `PlaceOrderUseCaseImpl`이 각 서비스를 불러 엮는다.

### 규칙 2 — 트랜잭션 경계는 유스케이스 구현체에 있다

| 계층 | 선언 | 역할 |
|---|---|---|
| `*UseCaseImpl` | `@Transactional` (조회는 `readOnly = true`) | 경계를 연다 |
| `*Service` | `@Transactional(propagation = MANDATORY)` | 참여만 한다 |

그래서 `PlaceOrderUseCase`에서 재고를 차감한 뒤 쿠폰 검증이 실패하면 재고 차감도 함께 롤백된다. 이 동작은 `CommerceScenarioTest.placeOrderRollsBackStock`이 HTTP로 검증한다.

### 주문 흐름의 순서

```
memberService.ensureExists(memberId)
for item in items (productId 오름차순):          ← 여러 주문이 같은 상품들을 잡을 때 순서를 맞춘다
    product = productService.decreaseStock(...)
    lines += OrderLine(스냅샷: 상품명, 단가, 수량)
discount = couponService.calculateDiscount(issuedCouponId, memberId, Order.totalOf(lines))
order    = orderService.place(memberId, lines, issuedCouponId, discount)
couponService.use(issuedCouponId, memberId, order.id)   ← 주문 id 가 생긴 뒤에 사용 처리
```

### 결제와 외부 호출

`PaymentGatewayPort`는 거절을 예외가 아니라 `PaymentApproval.failure(...)`로 돌려준다. 예외를 던지면 트랜잭션이 롤백되어 거절 기록이 남지 않기 때문이다. 거절된 결제는 `FAILED`로 저장되고 주문은 `PENDING_PAYMENT`로 남는다.

**트레이드오프:** PG 호출이 DB 트랜잭션 안에 있다. 가짜 PG라 문제없지만, 실제 PG를 붙이면 "PG는 승인했는데 DB 커밋은 실패"하는 경우가 생길 수 있다. 그때는 READY 저장 → 트랜잭션 밖에서 PG 호출 → 결과 반영을 별도 트랜잭션으로 나누고, 실패하면 망 취소를 보내는 구조로 바꾼다.

---

## 7. 예외 처리

```
InsufficientStockException  extends  ConflictException  extends  BusinessException
                                                                  │ ErrorCode
                                                                  ▼
                                                   GlobalExceptionHandler → HttpStatus
```

| 공통 타입 | 응답 | 이 프로젝트의 하위 타입 |
|---|---|---|
| `NotFoundException` | 404 | `MemberNotFound`, `ProductNotFound`, `CouponNotFound`, `OrderNotFound`, `PaymentNotFound` |
| `InvalidInputException` | 400 | 도메인 불변식 위반, 알 수 없는 enum 값 |
| `ConflictException` | 409 | `DuplicateEmail`, `InsufficientStock`, `CouponUnavailable`, `InvalidOrderStatus`, `InvalidPaymentStatus`, `AlreadyPaid` |

`GlobalExceptionHandler`에는 `OptimisticLockingFailureException` → 409 하나만 추가했다. 도메인 예외가 아니라 영속성 계층이 던지는 예외라서다. 도메인 예외는 여전히 `BusinessException` 하나로 처리한다.

---

## 8. 페이지네이션과 API 문서

목록 조회(`GET /api/products`)는 `PageQuery`/`PageResult`를 쓴다. Spring Data의 `Pageable`은 어댑터 안에서만 쓴다. 기본값은 `page=0`, `size=20`(1~100)이고 `id` 오름차순으로 정렬한다.

OpenAPI 애너테이션은 웹 계층에만 붙인다. 태그 이름 앞에 번호(1. Member … 5. Payment)를 붙여 Swagger UI에서 흐름 순서대로 보이게 했다.

---

## 9. 영속성

- 도메인 모델과 JPA 엔티티는 따로 있다. 수정할 때는 기존 행을 읽어 바뀐 부분만 반영하고 `save()`를 명시적으로 호출한다.
- **낙관적 락:** `product`, `coupon`, `issued_coupon`, `orders`에 `@Version`이 있다. 어댑터는 같은 트랜잭션에서 처음 읽은 엔티티(영속성 컨텍스트에 캐시된 것)에 변경을 반영하므로, 버전 비교 기준은 유스케이스가 처음 조회한 시점이다.
- **유니크 제약:** `member.email`, `issued_coupon(coupon_id, member_id)`. 애플리케이션에서 먼저 확인하지만, 동시 요청은 DB 제약이 마지막으로 막는다.
- **주문 상품**은 `@ElementCollection`(`order_line` 테이블)이다. 주문과 생명주기가 같다.
- `order`는 SQL 예약어라 테이블 이름은 `orders`다.
- **스키마는 Flyway 가 만든다.** `db/migration/{vendor}/V*.sql` 이 스키마의 원본이고, Hibernate 는 `ddl-auto: validate` 로 엔티티가 그와 맞는지만 확인한다. 엔티티 코드가 DB 스키마를 결정하지 않는다.
  - 한 번 적용된 마이그레이션은 고치지 않는다. 변경은 `V2__...` 로 추가한다.
  - 도메인 사이에는 FK 를 두지 않는다. 도메인 경계(식별자로만 참조)를 테이블에서도 지킨다. 같은 도메인 안의 `orders ↔ order_line` 만 FK 가 있다.
  - enum 은 `varchar` 로 저장한다. 값이 늘어도 DDL 변경이 필요 없고 DB 를 옮기기 쉽다.
  - `{vendor}` 폴더라서 DB 를 바꾸면(`DB_URL` 만 변경) 그 DB 용 마이그레이션 폴더(`mysql/`, `postgresql/`)를 추가하면 된다. 그 DB 의 JDBC 드라이버와 Flyway DB 모듈(예: `flyway-mysql`)도 함께 추가한다.
- **DB 연결은 환경 변수로 받는다**(`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`). 기본값은 파일 기반 H2 다.

---

## 10. 테스트 전략

**82건.**

| 테스트 | 건수 | 띄우는 것 | 보는 것 |
|---|---|---|---|
| `ArchitectureTest` | 16 | 없음 | 5장의 구조 규칙 |
| `*/domain/*Test` (Member, Product, Coupon, IssuedCoupon, Order, Payment) | 25 | 없음 | 도메인 불변식, 상태 전이, 할인 계산 |
| `*/application/*ServiceTest` (Member, Coupon, Payment) | 10 | 없음 (가짜 포트) | 서비스 흐름, PG 승인/거절 |
| `usecase/order/PlaceOrderUseCaseTest`, `usecase/payment/PayOrderUseCaseTest` | 5 | 없음 (Mockito) | 도메인 간 호출 순서와 값 |
| `usecase/TransactionBoundaryTest` | 2 | 스프링 + H2 | `MANDATORY`, 경계 안 롤백 |
| `CommerceScenarioTest` | 8 | 스프링 + H2 | 전체 흐름, 결제 거절, 취소, 주문 롤백, 409/404/400 |
| `common/web/GlobalExceptionHandlerTest` | 5 | 스프링 + H2 | 에러 응답 형식 |
| `ApiApplicationTests` | 2 | 스프링 | 컨텍스트, `/hello` |
| `CallTraceTest` | 3 | 스프링 + H2 + 트레이싱 | 한 traceId 로 전 계층이 이어짐, 에러 본문 traceId, 비밀번호 미노출 |
| `common/logging/*Test` (LogValueFormatter, SqlCallTraceListener) | 6 | 없음 | 값 요약·마스킹, SQL 자리별 컬럼 판별 |

통합 테스트는 같은 인메모리 DB를 함께 쓴다. 그래서 테스트마다 새 회원·상품·쿠폰을 만들고 id를 가정하지 않는다.

Product와 Order는 서비스가 얇아 서비스 단위 테스트를 따로 두지 않았다. 대신 도메인 테스트와 유스케이스·시나리오 테스트가 그 동작을 검증한다.

---

## 11. 새 도메인을 추가하는 순서

`shipping`을 예로 들면:

1. `shipping/domain/` — 모델, 예외(`NotFound`/`InvalidInput`/`ConflictException` 상속)
2. `shipping/application/port/out/` — 포트(인터페이스만)
3. `shipping/application/ShippingService` — `MANDATORY`, 포트에만 의존
4. `shipping/adapter/out/persistence/` — 엔티티, 리포지토리, 어댑터
5. `usecase/shipping/` — 인터페이스, `dto/`, `impl/`(`@Transactional`)
6. `controller/shipping/` — 컨트롤러, `dto/`(도메인 타입 금지, enum은 문자열로)
7. 다른 도메인과 엮이면 **주도하는 도메인의 유스케이스 구현체**에서 엮는다
8. 테스트 → `./gradlew test`

---

## 12. 설계 결정과 트레이드오프

**재고와 쿠폰을 결제가 아니라 주문할 때 잡는다.**
→ 얻은 것: 결제 단계에서 "재고가 없어 결제 실패"가 없다. 결제는 주문 확정만 한다.
→ 내준 것: 결제하지 않은 주문이 재고를 붙잡고 있다. 일정 시간 뒤 자동 취소하는 배치가 필요하다(미구현).

**PG 거절을 예외가 아니라 결과 값으로 돌려준다.**
→ 얻은 것: 거절 기록이 남고, 주문은 그대로라 다시 결제할 수 있다.
→ 내준 것: 클라이언트가 `201` 응답의 `status`를 확인해야 한다.

**웹 계층이 도메인 enum을 모르게 했다.**
→ 얻은 것: 도메인 enum 이름을 바꿔도 API 계약이 함께 흔들리지 않는다.
→ 내준 것: 허용 값을 `@Pattern`과 `allowableValues`에 한 번 더 적어야 한다.

**낙관적 락을 쓴다.**
→ 얻은 것: 락 대기 없이 동시 수정을 감지한다.
→ 내준 것: 인기 상품에 주문이 몰리면 409가 많아진다. 그때는 조건부 UPDATE(`stock = stock - ? WHERE stock >= ?`)나 비관적 락, Redis 재고로 바꾼다.

**유스케이스 패키지를 도메인별로 나눴다.**
→ 템플릿에서 보류해 둔 결정을 도메인이 다섯 개가 되면서 실행했다. 패키지 경로가 바뀌어 `ArchitectureTest` 패턴도 함께 고쳤다.

---

## 13. 아직 하지 않은 것

- 인증/인가 — `memberId`를 요청 본문으로 받는다. 주문·결제의 본인 확인도 없다.
- 환불과 결제 후 취소, 부분 취소
- 실제 PG 연동, 결제 멱등키
- 결제 대기 주문 자동 만료
- 주문·결제 목록 조회
- 운영용 관측 스택 구성 (보존 기간, 저장소, 인증). 작업 공간의 `infra/` 는 로컬 분석용이다
- 운영 DB (지금은 H2 만 마이그레이션이 있다)

---

## 14. 호출 추적

### 목표

요청 하나가 **어디서 시작해 어디까지 이어졌는지**를 transaction id 하나로 따라간다. 그다음 단계로 이 데이터를 OpenTelemetry 로 내보내 Grafana 에서 호출 하나의 영향을 분석한다.

### transaction id = traceId

transaction id 를 따로 만들지 않고 **OpenTelemetry traceId** 를 쓴다(Micrometer Tracing + OTel 브리지).

- 로그 MDC(`traceId`, `spanId`), 응답 헤더 `X-Transaction-Id`, 에러 본문 `traceId`, 스팬이 모두 같은 값이다.
- W3C `traceparent` 를 이어받고 내보내므로, 서비스가 늘어나도 한 trace 로 이어진다.
- 나중에 Loki(로그)와 Tempo(트레이스)를 traceId 로 바로 연결할 수 있다.

### 기록 지점

| 지점 | 구현 | 로거 | 남기는 것 |
|---|---|---|---|
| 루트 스팬 | Spring Boot `ServerHttpObservationFilter` | — | traceId 생성/이어받기 |
| filter | `AccessLogFilter` | `call-trace.http` | 메서드·URI·클라이언트, 상태·소요 시간, 응답 헤더 |
| interceptor | `CallTraceInterceptor` | `call-trace.interceptor` | 매핑된 경로 패턴과 핸들러, 예외 여부 |
| controller · usecase · service · adapter(port) | `LayerCallTracingAspect` (AOP) | `call-trace.layer` | 진입(인자), 종료(소요 시간·결과 요약), 예외. **호출마다 스팬 하나** |
| 트랜잭션 | `TransactionCallTraceListener` | `call-trace.tx` | begin / commit / rollback |
| DB | datasource-micrometer(스팬) + `SqlCallTraceListener`(로그) | `call-trace.sql` | 쿼리, 바인딩 값(마스킹), 소요 시간, 실패, SLOW |

- **AOP 대상은 패키지 이름으로 고른다.** `common` 이 도메인 타입을 import 하지 않기 위해서다(5장 규칙 5). 새 도메인을 같은 구조로 추가하면 자동으로 대상이 된다.
- **어댑터 로그에는 구현한 포트 이름을 붙인다**(`port=ProductRepositoryPort`). 포트 → 어댑터 연결이 로그에 드러난다.
- **AOP 는 트랜잭션 프록시보다 바깥에서 돈다.** 그래서 `→ usecase` → `┌ tx begin` → ... → `└ tx commit/rollback` → `← usecase` 순서가 된다.
- 로그의 들여쓰기는 호출 깊이다(MDC `callDepth` 에도 들어 있다). 트리 구조의 정답은 spanId/parentSpanId 이다.
- Spring Data JPA 리포지토리 프록시는 대상에서 뺐다. 어댑터 스팬과 SQL 스팬이 그 구간을 덮는다.
- 쿼리가 언제 실행되는지는 JPA flush 시점에 달려 있다. INSERT·UPDATE 는 보통 `tx commit` 직전에 몰려서 찍힌다. 롤백되면 아예 실행되지 않는다.

### 민감 정보

- 파라미터 이름이 `password/secret/token/credential/encoded` 를 포함하면 값을 `****` 로 바꾼다.
- 문자열 안의 `password=...` 도 가린다(record `toString` 대비).
- `encode` 같은 메서드는 반환값(해시)을 남기지 않는다.
- SQL 바인딩 값은 컬럼 이름이 민감하거나 값이 BCrypt 해시 모양이면 가린다. 라이브러리 기본 쿼리 로거는 해시를 그대로 남겨서 껐다.
- `CallTraceTest.passwordsAreNeverLogged` 가 원문과 해시가 출력에 없는지 검증한다.

### 비용

모든 빈 호출을 INFO 로 남기고 스팬을 만든다. 개발·분석용 설정이다. 운영에서는 `app.call-trace.log-args/log-result` 를 끄거나, `call-trace.*` 로거 레벨을 올리거나, `management.tracing.sampling.probability` 를 낮춘다. 로그를 꺼도 스팬은 남는다.

### OpenTelemetry 내보내기와 Grafana

`otel` 프로필을 켜면 트레이스·로그·메트릭을 OTLP 로 `OTEL_EXPORTER_OTLP_ENDPOINT`(기본 `http://localhost:4318`)에 내보낸다. 기본 실행에서는 아무것도 내보내지 않는다(Collector 없이 켜면 접속 오류가 계속 찍히기 때문).

```
앱 (otel 프로필) ──OTLP/HTTP :4318──► OTel Collector ─┬─► Tempo       트레이스 (+ 스팬 메트릭·서비스 그래프 → Prometheus)
                                                       ├─► Loki        로그 (trace_id, span_id, scope_name 은 structured metadata)
                                                       └─► Prometheus  메트릭 (app_layer_call_*, http_server_requests_*)
                                                                  │
                                                               Grafana  traceId 로 세 저장소를 서로 연결
```

| 신호 | 앱 쪽 | 저장소 |
|---|---|---|
| 트레이스 | Micrometer Tracing → OTel SDK → `opentelemetry-exporter-otlp` | Tempo |
| 로그 | Logback `OpenTelemetryAppender` (`logback-spring.xml`, `OpenTelemetryLogConfig`) | Loki |
| 메트릭 | `micrometer-registry-otlp`, `app.layer.call`·`http.server.requests` 히스토그램 | Prometheus (OTLP 수신) |

- **스팬 이름은 `Class.method`** 다. Micrometer 는 스팬 이름을 소문자-하이픈으로 바꾸는데(`product-service.decrease-stock`), Tempo 에서 그대로 읽고 검색하도록 `TracingConfig` 가 Spring Boot 의 기본 트레이싱 핸들러를 바꿨다. 계층 스팬에는 `layer`, `class`, `method`, `port` 속성이 있다.
- **DB 스팬**은 datasource-micrometer 가 만든다(`query`, `result-set`, `connection`). `peer.service=h2` 라 서비스 그래프에 DB 노드로 나온다.
- **로그 레코드**는 OTel 컨텍스트에서 trace_id/span_id 를 받는다. 로거 이름(`call-trace.sql` 등)은 Loki 의 `scope_name` 이다.

#### 로컬 인프라 (작업 공간의 `../infra/`)

인프라는 api 밖에 있다. api 는 인프라 파일을 참조하지 않고 **OTLP 엔드포인트(`OTEL_EXPORTER_OTLP_ENDPOINT`, 기본 `http://localhost:4318`)로만** 연결된다. 작업 공간 루트의 `Makefile` 이 둘을 엮는다(`make up`, `make down`).

| 컴포넌트 | 버전 | 포트 |
|---|---|---|
| OTel Collector (contrib) | 0.165.0 | 4317 gRPC, 4318 HTTP |
| Tempo | 2.10.10 | 3200 |
| Loki | 3.6.23 | 3100 |
| Prometheus | v3.13.5 | 9090 |
| Grafana | 12.4.16 | 3000 (익명 Admin) |

데이터소스는 provisioning 으로 서로 연결돼 있다.

- Tempo 스팬 → **Logs for this span**: `{service_name="api"} | trace_id="<traceId>"`
- Tempo 스팬 → **Metrics**: 그 `class`/`method` 의 p95, 오류 수
- Loki 로그의 `trace_id` → Tempo 트레이스
- Prometheus exemplar → Tempo 트레이스

#### 대시보드: Call Trace — 호출 하나의 영향 분석

`../infra/observability/grafana/build_dashboard.py` 가 `dashboards/call-trace.json` 을 만든다(수정은 스크립트에서 하고 다시 실행).

1. **호출 찾기** — 최근 요청, 실패한 요청(`span.outcome != "SUCCESS"`), **영향 분석**(`class`/`method` 변수로 그 메서드를 거친 모든 호출). Trace ID 를 누르면 아래 영역이 그 호출로 바뀐다.
2. **선택한 호출** — 스팬 트리(filter → controller → usecase → service → adapter → SQL), 그 traceId 의 모든 로그(시간순), 실행한 SQL, 트랜잭션·예외.
3. **계층별 지표** — 계층별 p95, HTTP 요청 수, 느린 메서드 Top 15, 예외가 난 메서드, 서비스 그래프.

#### Explore 에서 쓰는 TraceQL·LogQL 예시

```
{span.class="ProductService" && span.method="decreaseStock"}   # 재고를 차감한 모든 호출
{resource.service.name="api" && status=error}                  # 예외로 끝난 스팬이 있는 호출
{span.layer="adapter" && duration > 50ms}                       # 느린 어댑터 호출
{span.layer="usecase"} >> {name="query"}                        # SQL 을 실행한 유스케이스 호출
```

```
{service_name="api"} | trace_id="<traceId>"                            # 한 호출의 모든 로그
{service_name="api"} | scope_name="call-trace.sql" |= "update product"  # 상품을 수정한 SQL
```

### 호출 그래프 API (대시보드용)

`GET /internal/call-graph` 가 실행 중인 스프링 컨텍스트에서 호출 그래프를 만들어 돌려준다(`common/logging/CallGraphController`). 작업 공간의 `dashboard/` 가 이것으로 노드·간선을 그리고, Tempo 트레이스를 그 위에서 재생한다.

| 항목 | 얻는 곳 |
|---|---|
| 노드 | 계층 AOP 가 추적하는 빈(controller · usecase · service · adapter). id 는 클래스 단순 이름 = 스팬 속성 `class` |
| 간선 | `getDependenciesForBean` — 생성자 주입 관계 |
| DB 노드 | 어댑터가 Spring Data 리포지토리를 주입받으면 `db` 로 잇는다. 이름은 `spring.datasource.name` |
| 외부 시스템 노드 | 어댑터에 `@ExternalSystem("PG")` 를 붙이면 `ext:PG` 로 잇는다 |
| 엔드포인트 | `RequestMappingHandlerMapping` — 메서드, 경로, 처리하는 컨트롤러 메서드 |

- 코드를 읽지 않고 컨텍스트에서 읽으므로 빈·엔드포인트를 추가하면 그래프에 바로 반영된다.
- `/actuator`, `/internal` 요청은 추적하지 않는다(`TracingConfig.skipInfrastructureRequests`). 헬스체크와 대시보드 폴링이 트레이스 목록을 덮지 않게 하기 위해서다. 호출 로그(`call-trace.http`)에서도 뺐다.
- 내부 진단용이다. 운영에 노출한다면 접근 제어를 붙인다.
- 대시보드가 호출 직후 트레이스를 재생할 수 있도록 지연을 줄였다: 앱의 스팬 내보내기 주기 500ms(`otel` 프로필), Collector 배치 500ms, Tempo `trace_idle_period` 2s.
