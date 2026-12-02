package com.example.api.usecase.order.dto;

import java.util.List;

public record PlaceOrderAppRequest(Long memberId, List<OrderItemAppRequest> items, Long issuedCouponId) {

    public PlaceOrderAppRequest {
        items = items == null ? List.of() : List.copyOf(items);
    }

    public record OrderItemAppRequest(Long productId, int quantity) {
    }
}
