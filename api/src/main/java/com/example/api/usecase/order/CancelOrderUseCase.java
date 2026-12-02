package com.example.api.usecase.order;

import com.example.api.usecase.order.dto.OrderAppResponse;

/** 결제 전 주문 취소. 재고와 쿠폰을 되돌린다. */
public interface CancelOrderUseCase {

    OrderAppResponse cancel(Long orderId);
}
