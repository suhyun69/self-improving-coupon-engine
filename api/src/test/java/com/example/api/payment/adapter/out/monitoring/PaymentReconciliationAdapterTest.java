package com.example.api.payment.adapter.out.monitoring;

import com.example.api.common.logging.ErrorSignals;
import com.example.api.payment.domain.Payment;
import com.example.api.payment.domain.PaymentApproval;
import com.example.api.payment.domain.PaymentMethod;
import com.example.api.payment.domain.PaymentStatus;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * PG 승인 건수와 커밋된 승인 결제 건수를 따로 세어, 승인 후 롤백(돈은 나갔는데 기록 없음)을 잡는지 본다.
 */
class PaymentReconciliationAdapterTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private MeterRegistry meterRegistry;
    private PaymentReconciliationAdapter adapter;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        adapter = new PaymentReconciliationAdapter(meterRegistry, new ErrorSignals(meterRegistry));
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    private static Payment completed(PaymentApproval approval) {
        Payment payment = Payment.reconstitute(10L, 1L, 95000, PaymentMethod.CARD, PaymentStatus.READY,
                null, null, NOW, null);
        payment.complete(approval, NOW);
        return payment;
    }

    private void finishTransaction(int status) {
        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCompletion(status);
        }
    }

    private double count(String name, String... tags) {
        return meterRegistry.find(name).tags(tags).counter().count();
    }

    @Test
    @DisplayName("승인 후 커밋되면 PG 승인 수와 커밋 수가 같다")
    void approvedAndCommitted() {
        adapter.gatewayResponded(completed(PaymentApproval.success("TX-1")));
        finishTransaction(TransactionSynchronization.STATUS_COMMITTED);

        assertThat(count(PaymentReconciliationAdapter.PG_RESULTS, "result", "approved")).isEqualTo(1);
        assertThat(count(PaymentReconciliationAdapter.COMMITTED)).isEqualTo(1);
        assertThat(count(PaymentReconciliationAdapter.ORPHANED)).isZero();
    }

    @Test
    @DisplayName("승인 후 롤백되면 고아 승인으로 세고 SYSTEM 오류 신호를 남긴다")
    void approvedThenRolledBack() {
        adapter.gatewayResponded(completed(PaymentApproval.success("TX-2")));
        finishTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);

        assertThat(count(PaymentReconciliationAdapter.COMMITTED)).isZero();
        assertThat(count(PaymentReconciliationAdapter.ORPHANED)).isEqualTo(1);
        assertThat(count(ErrorSignals.METRIC, "category", "SYSTEM", "code", PaymentReconciliationAdapter.ORPHAN_CODE))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("거절은 롤백돼도 돈이 나가지 않았으므로 고아 승인이 아니다")
    void declinedIsNotTracked() {
        adapter.gatewayResponded(completed(PaymentApproval.failure("한도 초과")));
        finishTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);

        assertThat(count(PaymentReconciliationAdapter.PG_RESULTS, "result", "declined")).isEqualTo(1);
        assertThat(count(PaymentReconciliationAdapter.ORPHANED)).isZero();
        assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
    }

    @Test
    @DisplayName("한 번도 일어나지 않은 카운터도 0 으로 존재한다(알림 규칙이 '값 없음'에 걸리지 않게)")
    void countersExistFromStart() {
        assertThat(count(PaymentReconciliationAdapter.ORPHANED)).isZero();
        assertThat(count(PaymentReconciliationAdapter.COMMITTED)).isZero();
    }
}
