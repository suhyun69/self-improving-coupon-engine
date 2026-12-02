package com.example.api.order.domain;

public enum OrderStatus {
    /** 주문 생성, 결제 대기. 재고와 쿠폰은 이미 잡혀 있다. */
    PENDING_PAYMENT,
    /** 결제 완료. */
    PAID,
    /** 결제 전 취소. 재고와 쿠폰은 되돌려졌다. */
    CANCELLED
}
