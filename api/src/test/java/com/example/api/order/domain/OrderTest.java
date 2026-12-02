package com.example.api.order.domain;

import com.example.api.common.exception.InvalidInputException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final List<OrderLine> LINES = List.of(
            new OrderLine(1L, "키보드", 50000, 2),
            new OrderLine(2L, "마우스", 20000, 1));

    @Test
    @DisplayName("금액은 줄별 합계에서 할인액을 뺀 값이다")
    void amounts() {
        Order order = Order.place(1L, LINES, 9L, 5000, NOW);

        assertThat(order.getTotalAmount()).isEqualTo(120000);
        assertThat(order.getDiscountAmount()).isEqualTo(5000);
        assertThat(order.getPaymentAmount()).isEqualTo(115000);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
    }

    @Test
    @DisplayName("할인액은 주문 금액을 넘을 수 없고, 쿠폰 없이 할인할 수 없다")
    void discountInvariants() {
        assertThatThrownBy(() -> Order.place(1L, LINES, 9L, 120001, NOW)).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> Order.place(1L, LINES, null, 1000, NOW)).isInstanceOf(InvalidInputException.class);
    }

    @Test
    @DisplayName("빈 주문, 같은 상품 중복은 안 된다")
    void lineInvariants() {
        assertThatThrownBy(() -> Order.place(1L, List.of(), null, 0, NOW)).isInstanceOf(InvalidInputException.class);
        List<OrderLine> duplicated = List.of(new OrderLine(1L, "A", 1000, 1), new OrderLine(1L, "A", 1000, 2));
        assertThatThrownBy(() -> Order.place(1L, duplicated, null, 0, NOW)).isInstanceOf(InvalidInputException.class);
    }

    @Test
    @DisplayName("결제 대기 → 결제 완료. 결제된 주문은 다시 결제하거나 취소할 수 없다")
    void markPaid() {
        Order order = Order.place(1L, LINES, null, 0, NOW);
        order.markPaid(NOW);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(order.getPaidAt()).isEqualTo(NOW);
        assertThatThrownBy(() -> order.markPaid(NOW)).isInstanceOf(InvalidOrderStatusException.class);
        assertThatThrownBy(() -> order.cancel(NOW)).isInstanceOf(InvalidOrderStatusException.class);
    }

    @Test
    @DisplayName("취소된 주문은 결제할 수 없다")
    void cancel() {
        Order order = Order.place(1L, LINES, null, 0, NOW);
        order.cancel(NOW);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThatThrownBy(order::requirePayable).isInstanceOf(InvalidOrderStatusException.class);
    }
}
