package com.example.api.usecase.coupon.dto;

import com.example.api.coupon.domain.IssuedCoupon;

import java.time.Instant;

public record IssuedCouponAppResponse(
        Long id,
        Long couponId,
        Long memberId,
        String status,
        Long usedOrderId,
        Instant issuedAt,
        Instant usedAt
) {
    public static IssuedCouponAppResponse from(IssuedCoupon c) {
        return new IssuedCouponAppResponse(c.getId(), c.getCouponId(), c.getMemberId(), c.getStatus().name(),
                c.getUsedOrderId(), c.getIssuedAt(), c.getUsedAt());
    }
}
