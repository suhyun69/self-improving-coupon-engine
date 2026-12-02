package com.example.api.usecase.payment;

import com.example.api.common.exception.InvalidInputException;
import com.example.api.order.application.OrderService;
import com.example.api.order.domain.Order;
import com.example.api.order.domain.OrderLine;
import com.example.api.order.domain.OrderStatus;
import com.example.api.payment.application.PaymentService;
import com.example.api.payment.domain.Payment;
import com.example.api.payment.domain.PaymentApproval;
import com.example.api.payment.domain.PaymentMethod;
import com.example.api.usecase.payment.dto.PayOrderAppRequest;
import com.example.api.usecase.payment.dto.PaymentAppResponse;
import com.example.api.usecase.payment.impl.PayOrderUseCaseImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PayOrderUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private OrderService orderService;
    private PaymentService paymentService;
    private PayOrderUseCase useCase;

    @BeforeEach
    void setUp() {
        orderService = mock(OrderService.class);
        paymentService = mock(PaymentService.class);
        useCase = new PayOrderUseCaseImpl(orderService, paymentService);
        when(orderService.getPayable(1L)).thenReturn(Order.reconstitute(1L, 1L,
                List.of(new OrderLine(1L, "키보드", 50000, 2)), 5000, 9L, OrderStatus.PENDING_PAYMENT,
                NOW, null, null));
    }

    private static Payment completed(PaymentApproval approval) {
        Payment payment = Payment.reconstitute(10L, 1L, 95000, PaymentMethod.CARD,
                com.example.api.payment.domain.PaymentStatus.READY, null, null, NOW, null);
        payment.complete(approval, NOW);
        return payment;
    }

    @Test
    @DisplayName("할인 후 금액으로 결제하고, 승인되면 주문을 결제 완료로 바꾼다")
    void approved() {
        when(paymentService.pay(1L, 95000, PaymentMethod.CARD)).thenReturn(completed(PaymentApproval.success("TX")));

        PaymentAppResponse response = useCase.pay(new PayOrderAppRequest(1L, "CARD"));

        assertThat(response.status()).isEqualTo("APPROVED");
        verify(orderService).markPaid(1L);
    }

    @Test
    @DisplayName("거절되면 주문 상태를 바꾸지 않는다")
    void failed() {
        when(paymentService.pay(1L, 95000, PaymentMethod.CARD)).thenReturn(completed(PaymentApproval.failure("거절")));

        PaymentAppResponse response = useCase.pay(new PayOrderAppRequest(1L, "CARD"));

        assertThat(response.status()).isEqualTo("FAILED");
        verify(orderService, never()).markPaid(anyLong());
    }

    @Test
    @DisplayName("알 수 없는 결제 수단은 400")
    void unknownMethod() {
        assertThatThrownBy(() -> useCase.pay(new PayOrderAppRequest(1L, "BITCOIN")))
                .isInstanceOf(InvalidInputException.class);
    }
}
