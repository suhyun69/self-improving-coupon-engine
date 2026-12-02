package com.example.api.payment.adapter.out.monitoring;

import com.example.api.common.exception.ErrorCategory;
import com.example.api.common.logging.ErrorSignals;
import com.example.api.payment.application.port.out.PaymentReconciliationPort;
import com.example.api.payment.domain.Payment;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * PG 승인과 DB 커밋을 따로 세어 어긋남을 실시간으로 잡는다.
 *
 * <ul>
 *   <li>{@value #PG_RESULTS}{result=approved|declined}: PG 가 응답한 순간</li>
 *   <li>{@value #COMMITTED}: 승인 결제가 실제로 커밋된 뒤(afterCompletion)</li>
 *   <li>{@value #ORPHANED}: 승인됐는데 트랜잭션이 롤백됨. 돈은 나갔는데 기록이 없다. 0 이 아니면 버그</li>
 * </ul>
 *
 * <p>Prometheus 에서는 {@code app_payment_approvals_orphaned_total} 이 늘면 바로 알 수 있고,
 * {@code pg_results{result="approved"} - approvals_committed} 로 교차 검증할 수 있다.
 * 롤백되면 {@link ErrorSignals} 로 SYSTEM/{@value #ORPHAN_CODE} 신호도 남겨 그 요청의 트레이스·로그에 표시한다.
 */
@Component
public class PaymentReconciliationAdapter implements PaymentReconciliationPort {

    static final String PG_RESULTS = "app.payment.pg.results";
    static final String COMMITTED = "app.payment.approvals.committed";
    static final String ORPHANED = "app.payment.approvals.orphaned";
    static final String ORPHAN_CODE = "ORPHAN_PG_APPROVAL";

    private final MeterRegistry meterRegistry;
    private final ErrorSignals signals;

    public PaymentReconciliationAdapter(MeterRegistry meterRegistry, ErrorSignals signals) {
        this.meterRegistry = meterRegistry;
        this.signals = signals;
        // 한 번도 안 일어나도 0 으로 보이도록 미리 만든다(알림 규칙이 "값 없음"과 "0"을 구분하지 않게)
        meterRegistry.counter(PG_RESULTS, "result", "approved");
        meterRegistry.counter(PG_RESULTS, "result", "declined");
        meterRegistry.counter(COMMITTED);
        meterRegistry.counter(ORPHANED);
    }

    @Override
    public void gatewayResponded(Payment payment) {
        boolean approved = payment.isApproved();
        meterRegistry.counter(PG_RESULTS, "result", approved ? "approved" : "declined").increment();
        if (!approved) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            // 트랜잭션 밖에서 불렸다면 커밋 여부를 알 수 없다. 구조가 바뀌었다는 신호라 남긴다.
            signals.record(ErrorCategory.SYSTEM, "PG_APPROVAL_OUTSIDE_TX", null, describe(payment));
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) {
                    meterRegistry.counter(COMMITTED).increment();
                    return;
                }
                meterRegistry.counter(ORPHANED).increment();
                signals.record(ErrorCategory.SYSTEM, ORPHAN_CODE,
                        new IllegalStateException("PG 승인 후 결제 기록이 롤백됨"),
                        "PG 는 승인했는데 결제 기록이 롤백됐다. 망 취소가 필요하다. "
                                + describe(payment) + ", txStatus=" + (status == STATUS_ROLLED_BACK ? "ROLLED_BACK" : "UNKNOWN"));
            }
        });
    }

    private static String describe(Payment payment) {
        return "orderId=" + payment.getOrderId() + ", paymentId=" + payment.getId()
                + ", amount=" + payment.getAmount() + ", pgTransactionId=" + payment.getPgTransactionId();
    }
}
