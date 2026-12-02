package com.example.api.controller.order.dto;

import com.example.api.usecase.order.dto.PlaceOrderAppRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "주문 요청")
public record PlaceOrderWebRequest(
        @Schema(example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "memberId는 필수입니다.")
        Long memberId,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty(message = "items는 하나 이상이어야 합니다.")
        @Size(max = 50, message = "items는 50개를 넘을 수 없습니다.")
        List<@Valid OrderItemWebRequest> items,

        @Schema(description = "사용할 지급 쿠폰 id(issuedCouponId). 생략하면 쿠폰 없이 주문", example = "1")
        Long issuedCouponId
) {
    @Schema(name = "PlaceOrderItem")
    public record OrderItemWebRequest(
            @Schema(example = "1") @NotNull(message = "productId는 필수입니다.") Long productId,
            @Schema(example = "2")
            @NotNull(message = "quantity는 필수입니다.")
            @Min(value = 1, message = "quantity는 1 이상이어야 합니다.")
            @Max(value = 999, message = "quantity는 999 이하여야 합니다.")
            Integer quantity
    ) {
    }

    public PlaceOrderAppRequest toAppRequest() {
        return new PlaceOrderAppRequest(memberId,
                items.stream().map(i -> new PlaceOrderAppRequest.OrderItemAppRequest(i.productId(), i.quantity())).toList(),
                issuedCouponId);
    }
}
