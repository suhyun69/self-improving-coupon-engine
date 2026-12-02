package com.example.api.usecase.order.dto;

import com.example.api.order.domain.Order;

import java.time.Instant;
import java.util.List;

public record OrderAppResponse(
        Long id,
        Long memberId,
        List<OrderLineAppResponse> lines,
        long totalAmount,
        long discountAmount,
        long paymentAmount,
        Long issuedCouponId,
        String status,
        Instant orderedAt,
        Instant paidAt,
        Instant cancelledAt
) {
    public record OrderLineAppResponse(Long productId, String productName, long unitPrice, int quantity, long amount) {
    }

    public static OrderAppResponse from(Order o) {
        return new OrderAppResponse(
                o.getId(),
                o.getMemberId(),
                o.getLines().stream()
                        .map(l -> new OrderLineAppResponse(l.productId(), l.productName(), l.unitPrice(), l.quantity(), l.amount()))
                        .toList(),
                o.getTotalAmount(),
                o.getDiscountAmount(),
                o.getPaymentAmount(),
                o.getIssuedCouponId(),
                o.getStatus().name(),
                o.getOrderedAt(),
                o.getPaidAt(),
                o.getCancelledAt());
    }
}
