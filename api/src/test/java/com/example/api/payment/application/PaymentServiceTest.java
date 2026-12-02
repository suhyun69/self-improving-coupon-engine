package com.example.api.payment.application;

import com.example.api.payment.application.port.out.PaymentGatewayPort;
import com.example.api.payment.application.port.out.PaymentRepositoryPort;
import com.example.api.payment.domain.AlreadyPaidException;
import com.example.api.payment.domain.Payment;
import com.example.api.payment.domain.PaymentApproval;
import com.example.api.payment.domain.PaymentMethod;
import com.example.api.payment.domain.PaymentStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentServiceTest {

    private FakePaymentRepository repository;
    private SwitchableGateway gateway;
    private List<Payment> reconciliation;
    private PaymentService service;

    @BeforeEach
    void setUp() {
        repository = new FakePaymentRepository();
        gateway = new SwitchableGateway();
        reconciliation = new ArrayList<>();
        service = new PaymentService(repository, gateway, reconciliation::add,
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    @DisplayName("PG 가 승인하면 APPROVED 결제가 저장된다")
    void approved() {
        Payment payment = service.pay(1L, 10000, PaymentMethod.CARD);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.APPROVED);
        assertThat(repository.findById(payment.getId()).orElseThrow().isApproved()).isTrue();
    }

    @Test
    @DisplayName("PG 응답(승인·거절)은 모두 정합성 감시 포트로 전달된다")
    void gatewayResultIsReportedForReconciliation() {
        Payment approved = service.pay(1L, 10000, PaymentMethod.CARD);
        gateway.approve = false;
        Payment declined = service.pay(2L, 10000, PaymentMethod.CARD);

        assertThat(reconciliation).extracting(Payment::getId).containsExactly(approved.getId(), declined.getId());
        assertThat(reconciliation).extracting(Payment::getStatus)
                .containsExactly(PaymentStatus.APPROVED, PaymentStatus.FAILED);
    }

    @Test
    @DisplayName("PG 가 거절해도 예외 없이 FAILED 결제가 저장되고, 다시 결제할 수 있다")
    void failedThenRetry() {
        gateway.approve = false;
        Payment failed = service.pay(1L, 10000, PaymentMethod.CARD);
        assertThat(failed.getStatus()).isEqualTo(PaymentStatus.FAILED);

        gateway.approve = true;
        assertThat(service.pay(1L, 10000, PaymentMethod.CARD).isApproved()).isTrue();
    }

    @Test
    @DisplayName("이미 승인된 주문은 다시 결제할 수 없다")
    void alreadyPaid() {
        service.pay(1L, 10000, PaymentMethod.CARD);

        assertThatThrownBy(() -> service.pay(1L, 10000, PaymentMethod.CARD)).isInstanceOf(AlreadyPaidException.class);
    }

    private static final class SwitchableGateway implements PaymentGatewayPort {
        boolean approve = true;

        @Override
        public PaymentApproval approve(Payment payment) {
            return approve ? PaymentApproval.success("TX-" + payment.getId()) : PaymentApproval.failure("거절");
        }
    }

    private static final class FakePaymentRepository implements PaymentRepositoryPort {
        private final Map<Long, Payment> store = new HashMap<>();
        private final AtomicLong sequence = new AtomicLong();

        @Override
        public Payment save(Payment p) {
            Long id = p.isNew() ? sequence.incrementAndGet() : p.getId();
            Payment saved = Payment.reconstitute(id, p.getOrderId(), p.getAmount(), p.getMethod(), p.getStatus(),
                    p.getPgTransactionId(), p.getFailureReason(), p.getRequestedAt(), p.getCompletedAt());
            store.put(id, saved);
            return saved;
        }

        @Override
        public Optional<Payment> findById(Long id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public boolean existsByOrderIdAndStatus(Long orderId, PaymentStatus status) {
            return store.values().stream().anyMatch(p -> p.getOrderId().equals(orderId) && p.getStatus() == status);
        }
    }
}
