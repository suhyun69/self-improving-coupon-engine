package com.example.api.usecase.coupon.dto;

import com.example.api.coupon.domain.Coupon;

import java.time.Instant;

public record CouponAppResponse(
        Long id,
        String name,
        String discountType,
        long discountValue,
        Long maxDiscountAmount,
        long minOrderAmount,
        int totalQuantity,
        int issuedQuantity,
        Instant validFrom,
        Instant validUntil,
        Instant createdAt
) {
    public static CouponAppResponse from(Coupon c) {
        return new CouponAppResponse(c.getId(), c.getName(), c.getDiscountType().name(), c.getDiscountValue(),
                c.getMaxDiscountAmount(), c.getMinOrderAmount(), c.getTotalQuantity(), c.getIssuedQuantity(),
                c.getValidFrom(), c.getValidUntil(), c.getCreatedAt());
    }
}
