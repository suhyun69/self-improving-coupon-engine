package com.example.api.controller.coupon.dto;

import com.example.api.usecase.coupon.dto.IssueCouponAppRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "쿠폰 지급 요청")
public record IssueCouponWebRequest(
        @Schema(example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "memberId는 필수입니다.")
        Long memberId
) {
    public IssueCouponAppRequest toAppRequest(Long couponId) {
        return new IssueCouponAppRequest(couponId, memberId);
    }
}
