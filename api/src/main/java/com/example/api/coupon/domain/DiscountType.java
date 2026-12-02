package com.example.api.coupon.domain;

public enum DiscountType {
    /** 정액 할인. discountValue 원을 뺀다. */
    FIXED,
    /** 정률 할인. discountValue % 를 뺀다(1~100). maxDiscountAmount 로 상한을 둘 수 있다. */
    RATE
}
