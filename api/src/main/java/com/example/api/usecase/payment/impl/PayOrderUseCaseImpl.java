package com.example.api.usecase.payment.impl;

import com.example.api.common.exception.InvalidInputException;
import com.example.api.order.application.OrderService;
import com.example.api.order.domain.Order;
import com.example.api.payment.application.PaymentService;
import com.example.api.payment.domain.Payment;
import com.example.api.payment.domain.PaymentMethod;
import com.example.api.usecase.payment.PayOrderUseCase;
import com.example.api.usecase.payment.dto.PayOrderAppRequest;
import com.example.api.usecase.payment.dto.PaymentAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 주문(order)과 결제(payment)를 조율한다.
 *
 * <p>트레이드오프: PG 호출이 DB 트랜잭션 안에서 일어난다. 가짜 PG라 문제가 없지만, 실제 PG를 붙이면
 * 승인 후 커밋 실패 시 "PG는 승인, DB는 롤백"이 생길 수 있다. 그때는 READY 저장 → 트랜잭션 밖 PG 호출 →
 * 결과 반영을 별도 트랜잭션으로 나누고, 실패 시 망 취소를 보내는 구조로 바꾼다.
 */
@Service
public class PayOrderUseCaseImpl implements PayOrderUseCase {

    private final OrderService orderService;
    private final PaymentService paymentService;

    public PayOrderUseCaseImpl(OrderService orderService, PaymentService paymentService) {
        this.orderService = orderService;
        this.paymentService = paymentService;
    }

    @Override
    @Transactional
    public PaymentAppResponse pay(PayOrderAppRequest request) {
        PaymentMethod method = toPaymentMethod(request.method());
        Order order = orderService.getPayable(request.orderId());
        Payment payment = paymentService.pay(order.getId(), order.getPaymentAmount(), method);
        if (payment.isApproved()) {
            orderService.markPaid(order.getId());
        }
        return PaymentAppResponse.from(payment);
    }

    /** 웹 계층은 도메인 enum 을 모르므로 문자열로 받아 여기서 바꾼다. */
    private static PaymentMethod toPaymentMethod(String value) {
        try {
            return PaymentMethod.valueOf(value);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new InvalidInputException("method가 올바르지 않습니다. value=" + value);
        }
    }
}
