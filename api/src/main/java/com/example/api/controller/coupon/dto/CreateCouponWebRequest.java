package com.example.api.controller.coupon.dto;

import com.example.api.usecase.coupon.dto.CreateCouponAppRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

@Schema(description = "쿠폰 발행 요청")
public record CreateCouponWebRequest(
        @Schema(example = "신규가입 10% 할인", maxLength = 100, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "name은 필수입니다.")
        @Size(max = 100, message = "name은 100자를 넘을 수 없습니다.")
        String name,

        @Schema(description = "FIXED: 정액, RATE: 정률", example = "RATE", allowableValues = {"FIXED", "RATE"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "discountType은 필수입니다.")
        @Pattern(regexp = "FIXED|RATE", message = "discountType은 FIXED 또는 RATE여야 합니다.")
        String discountType,

        @Schema(description = "FIXED면 원, RATE면 %(1~100)", example = "10", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "discountValue는 필수입니다.")
        @Min(value = 1, message = "discountValue는 1 이상이어야 합니다.")
        Long discountValue,

        @Schema(description = "최대 할인액(원). 정률 쿠폰의 상한", example = "5000")
        @Min(value = 1, message = "maxDiscountAmount는 1 이상이어야 합니다.")
        Long maxDiscountAmount,

        @Schema(description = "최소 주문 금액(원). 생략하면 0", example = "10000")
        @Min(value = 0, message = "minOrderAmount는 0 이상이어야 합니다.")
        Long minOrderAmount,

        @Schema(description = "총 발급 수량", example = "1000", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "totalQuantity는 필수입니다.")
        @Min(value = 1, message = "totalQuantity는 1 이상이어야 합니다.")
        Integer totalQuantity,

        @Schema(example = "2026-01-01T00:00:00Z", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "validFrom은 필수입니다.")
        Instant validFrom,

        @Schema(example = "2027-01-01T00:00:00Z", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "validUntil은 필수입니다.")
        Instant validUntil
) {
    public CreateCouponAppRequest toAppRequest() {
        return new CreateCouponAppRequest(name, discountType, discountValue, maxDiscountAmount,
                minOrderAmount == null ? 0L : minOrderAmount, totalQuantity, validFrom, validUntil);
    }
}
