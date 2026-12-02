package com.example.api.coupon.domain;

public enum IssuedCouponStatus {
    /** 지급됨, 사용 가능. */
    ISSUED,
    /** 주문에 사용됨. 주문이 취소되면 ISSUED 로 돌아간다. */
    USED
}
