package com.example.api.payment.domain;

public enum PaymentStatus {
    /** PG 승인 요청 전. */
    READY,
    /** PG 승인 완료. */
    APPROVED,
    /** PG 승인 거절. 같은 주문으로 다시 결제할 수 있다. */
    FAILED
}
