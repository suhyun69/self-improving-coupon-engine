package com.example.api.order.domain;

import com.example.api.common.exception.ConflictException;

public class InvalidOrderStatusException extends ConflictException {

    public InvalidOrderStatusException(Long orderId, OrderStatus current, String action) {
        super(current + " 상태의 주문은 " + action + "할 수 없습니다. orderId=" + orderId);
    }
}
