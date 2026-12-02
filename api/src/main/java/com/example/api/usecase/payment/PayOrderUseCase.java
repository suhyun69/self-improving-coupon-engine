package com.example.api.usecase.payment;

import com.example.api.usecase.payment.dto.PayOrderAppRequest;
import com.example.api.usecase.payment.dto.PaymentAppResponse;

/**
 * 주문 결제. 승인되면 주문을 PAID 로 바꾼다.
 * 거절돼도 예외를 던지지 않고 FAILED 결제를 돌려준다(주문은 PENDING_PAYMENT 로 남아 다시 결제할 수 있다).
 */
public interface PayOrderUseCase {

    PaymentAppResponse pay(PayOrderAppRequest request);
}
