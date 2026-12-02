package com.example.api.coupon.domain;

import com.example.api.common.exception.ConflictException;

/** 기간 만료, 수량 소진, 이미 사용, 최소 주문 금액 미달 등 쿠폰을 지금 쓸 수 없는 경우. */
public class CouponUnavailableException extends ConflictException {

    public CouponUnavailableException(String message) {
        super(message);
    }
}
