package com.example.api.payment.application.port.out;

import com.example.api.payment.domain.Payment;

/**
 * PG 응답과 우리 DB 결제 기록이 어긋나지 않는지 지켜본다.
 *
 * <p>PG 승인은 외부에서 이미 일어난 일이라 DB 트랜잭션이 롤백돼도 되돌려지지 않는다.
 * 그래서 "PG 가 승인한 건수"와 "승인 결제가 커밋된 건수"를 따로 세고,
 * 승인 후 롤백되면 바로 정합성 위반(망 취소 필요)으로 알린다. 응답 코드만 보면 409 로 정상처럼 보이는 경우다.
 */
public interface PaymentReconciliationPort {

    /** PG 응답을 결제에 반영한 직후(같은 트랜잭션 안)에 부른다. */
    void gatewayResponded(Payment payment);
}
