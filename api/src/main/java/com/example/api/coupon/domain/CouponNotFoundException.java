package com.example.api.coupon.domain;

import com.example.api.common.exception.NotFoundException;

public class CouponNotFoundException extends NotFoundException {

    private CouponNotFoundException(String message) {
        super(message);
    }

    public static CouponNotFoundException coupon(Long couponId) {
        return new CouponNotFoundException("쿠폰을 찾을 수 없습니다. couponId=" + couponId);
    }

    public static CouponNotFoundException issued(Long issuedCouponId) {
        return new CouponNotFoundException("지급된 쿠폰을 찾을 수 없습니다. issuedCouponId=" + issuedCouponId);
    }
}
