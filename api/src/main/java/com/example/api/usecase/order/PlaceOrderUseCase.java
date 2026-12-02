package com.example.api.usecase.order;

import com.example.api.usecase.order.dto.OrderAppResponse;
import com.example.api.usecase.order.dto.PlaceOrderAppRequest;

/** 주문. 회원 확인 → 재고 차감 → 쿠폰 할인 계산 → 주문 생성 → 쿠폰 사용을 한 트랜잭션으로 묶는다. */
public interface PlaceOrderUseCase {

    OrderAppResponse place(PlaceOrderAppRequest request);
}
