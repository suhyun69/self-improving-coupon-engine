package com.example.api.usecase.coupon.dto;

import java.time.Instant;

public record CreateCouponAppRequest(
        String name,
        String discountType,
        long discountValue,
        Long maxDiscountAmount,
        long minOrderAmount,
        int totalQuantity,
        Instant validFrom,
        Instant validUntil
) {
}
