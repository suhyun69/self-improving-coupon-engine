package com.example.api.controller.coupon.dto;

import com.example.api.usecase.coupon.dto.IssuedCouponAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "회원에게 지급된 쿠폰")
public record IssuedCouponWebResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "1") Long couponId,
        @Schema(example = "1") Long memberId,
        @Schema(example = "ISSUED", allowableValues = {"ISSUED", "USED"}) String status,
        @Schema(description = "사용한 주문 id. 미사용이면 null") Long usedOrderId,
        Instant issuedAt,
        Instant usedAt
) {
    public static IssuedCouponWebResponse from(IssuedCouponAppResponse r) {
        return new IssuedCouponWebResponse(r.id(), r.couponId(), r.memberId(), r.status(), r.usedOrderId(),
                r.issuedAt(), r.usedAt());
    }
}
