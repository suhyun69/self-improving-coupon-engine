# auto_logging

백엔드 작업 공간입니다.

## 구성

| 디렉터리 | 내용 |
|---|---|
| [api/](api/) | 커머스 API (Spring Boot 3.5, Java 21, 헥사고날 아키텍처) |

## api

[springboot-hexagonal-template](https://github.com/suhyun69/springboot-hexagonal-template)을 바탕으로 만든 커머스 API입니다. member, product, coupon, order, payment 다섯 도메인으로 아래 흐름을 구현했습니다.

```
회원가입 → 상품 등록 → 쿠폰 발행 → 쿠폰 지급 → 주문 → 결제
```

실행과 테스트:

```bash
cd api
./gradlew bootRun     # http://localhost:8080/swagger-ui.html
./gradlew test
```

JDK 21만 있으면 되고, DB는 내장 H2를 씁니다.

- API 목록, 커머스 규칙, curl 예시: [api/README.md](api/README.md)
- 패키지 구조, 의존 규칙, 트랜잭션 경계, 설계 트레이드오프: [api/architecture.md](api/architecture.md)
