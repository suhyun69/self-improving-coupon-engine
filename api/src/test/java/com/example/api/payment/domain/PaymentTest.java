package com.example.api.payment.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    @DisplayName("승인되면 APPROVED 와 PG 거래 번호가 남는다")
    void approve() {
        Payment payment = Payment.ready(1L, 10000, PaymentMethod.CARD, NOW);
        payment.complete(PaymentApproval.success("TX-1"), NOW);

        assertThat(payment.isApproved()).isTrue();
        assertThat(payment.getPgTransactionId()).isEqualTo("TX-1");
        assertThat(payment.getCompletedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("거절되면 FAILED 와 사유가 남는다")
    void fail() {
        Payment payment = Payment.ready(1L, 10000, PaymentMethod.CARD, NOW);
        payment.complete(PaymentApproval.failure("한도 초과"), NOW);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(payment.getFailureReason()).isEqualTo("한도 초과");
    }

    @Test
    @DisplayName("이미 끝난 결제는 다시 처리할 수 없다")
    void completeTwice() {
        Payment payment = Payment.ready(1L, 10000, PaymentMethod.CARD, NOW);
        payment.complete(PaymentApproval.success("TX-1"), NOW);

        assertThatThrownBy(() -> payment.complete(PaymentApproval.success("TX-2"), NOW))
                .isInstanceOf(InvalidPaymentStatusException.class);
    }
}
