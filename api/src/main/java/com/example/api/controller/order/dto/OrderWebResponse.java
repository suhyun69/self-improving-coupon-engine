package com.example.api.controller.order.dto;

import com.example.api.usecase.order.dto.OrderAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(description = "주문")
public record OrderWebResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "1") Long memberId,
        List<OrderLineWebResponse> lines,
        @Schema(description = "할인 전 금액", example = "100000") long totalAmount,
        @Schema(example = "5000") long discountAmount,
        @Schema(description = "결제할 금액", example = "95000") long paymentAmount,
        @Schema(example = "1") Long issuedCouponId,
        @Schema(example = "PENDING_PAYMENT", allowableValues = {"PENDING_PAYMENT", "PAID", "CANCELLED"}) String status,
        Instant orderedAt,
        Instant paidAt,
        Instant cancelledAt
) {
    @Schema(name = "OrderLine")
    public record OrderLineWebResponse(
            @Schema(example = "1") Long productId,
            @Schema(example = "무선 키보드") String productName,
            @Schema(example = "50000") long unitPrice,
            @Schema(example = "2") int quantity,
            @Schema(example = "100000") long amount
    ) {
    }

    public static OrderWebResponse from(OrderAppResponse r) {
        return new OrderWebResponse(
                r.id(), r.memberId(),
                r.lines().stream()
                        .map(l -> new OrderLineWebResponse(l.productId(), l.productName(), l.unitPrice(), l.quantity(), l.amount()))
                        .toList(),
                r.totalAmount(), r.discountAmount(), r.paymentAmount(), r.issuedCouponId(), r.status(),
                r.orderedAt(), r.paidAt(), r.cancelledAt());
    }
}
