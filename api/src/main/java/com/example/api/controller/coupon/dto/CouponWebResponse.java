package com.example.api.controller.coupon.dto;

import com.example.api.usecase.coupon.dto.CouponAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "쿠폰(정책)")
public record CouponWebResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "신규가입 10% 할인") String name,
        @Schema(example = "RATE") String discountType,
        @Schema(example = "10") long discountValue,
        @Schema(example = "5000") Long maxDiscountAmount,
        @Schema(example = "10000") long minOrderAmount,
        @Schema(example = "1000") int totalQuantity,
        @Schema(example = "0") int issuedQuantity,
        Instant validFrom,
        Instant validUntil,
        Instant createdAt
) {
    public static CouponWebResponse from(CouponAppResponse r) {
        return new CouponWebResponse(r.id(), r.name(), r.discountType(), r.discountValue(), r.maxDiscountAmount(),
                r.minOrderAmount(), r.totalQuantity(), r.issuedQuantity(), r.validFrom(), r.validUntil(),
                r.createdAt());
    }
}
