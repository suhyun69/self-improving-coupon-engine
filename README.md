# self-improving-coupon-engine

쿠폰 엔진 백엔드 저장소입니다. 기존 `auto_logging_v1` 작업 공간의 커머스 API를 출발점으로 가져왔습니다.

## 구성

| 디렉터리 | 내용 |
|---|---|
| [api/](api/) | 커머스 API (Spring Boot 3.5, Java 21, 헥사고날 아키텍처) |

## api

[springboot-hexagonal-template](https://github.com/suhyun69/springboot-hexagonal-template)을 바탕으로 만든 커머스 API입니다. member, product, coupon, order, payment 다섯 도메인으로 아래 흐름을 구현했습니다.

```
회원가입 → 상품 등록 → 쿠폰 발행 → 쿠폰 지급 → 주문 → 결제
```

쿠폰 쪽에서 현재 지원하는 기능은 다음과 같습니다.

- 정액(`FIXED`)·정률(`RATE`) 할인, 정률 할인의 최대 할인액 상한
- 발행 수량, 유효 기간, 최소 주문 금액 제한
- 회원당 같은 쿠폰 한 장 지급, 주문 시 사용하고 주문 취소 시 복구

## 시작하기

JDK 21만 있으면 되고, DB는 내장 H2를 씁니다.

```bash
git clone https://github.com/suhyun69/self-improving-coupon-engine.git
cd self-improving-coupon-engine/api
./gradlew bootRun     # http://localhost:8080/swagger-ui.html
./gradlew test
```

## 문서

- API 목록, 커머스 규칙, curl 예시: [api/README.md](api/README.md)
- 패키지 구조, 의존 규칙, 트랜잭션 경계, 설계 트레이드오프: [api/architecture.md](api/architecture.md)
