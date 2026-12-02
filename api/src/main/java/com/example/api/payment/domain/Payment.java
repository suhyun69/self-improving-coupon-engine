package com.example.api.payment.domain;

import com.example.api.common.exception.InvalidInputException;

import java.time.Instant;
import java.util.Objects;

/**
 * 결제 한 건. 주문은 식별자로만 참조한다.
 *
 * <pre>
 * READY ──approve()──► APPROVED
 *   └─────fail()─────► FAILED
 * </pre>
 */
public class Payment {

    public static final int MAX_FAILURE_REASON_LENGTH = 200;

    private final Long id;
    private final Long orderId;
    private final long amount;
    private final PaymentMethod method;
    private PaymentStatus status;
    private String pgTransactionId;
    private String failureReason;
    private final Instant requestedAt;
    private Instant completedAt;

    private Payment(Long id, Long orderId, long amount, PaymentMethod method, PaymentStatus status,
                    String pgTransactionId, String failureReason, Instant requestedAt, Instant completedAt) {
        if (orderId == null) {
            throw new InvalidInputException("orderId는 필수입니다.");
        }
        if (amount < 0) {
            throw new InvalidInputException("amount는 0 이상이어야 합니다.");
        }
        if (method == null) {
            throw new InvalidInputException("method는 필수입니다.");
        }
        this.id = id;
        this.orderId = orderId;
        this.amount = amount;
        this.method = method;
        this.status = Objects.requireNonNull(status, "status는 필수입니다.");
        this.pgTransactionId = pgTransactionId;
        this.failureReason = failureReason;
        this.requestedAt = Objects.requireNonNull(requestedAt, "requestedAt은 필수입니다.");
        this.completedAt = completedAt;
    }

    public static Payment ready(Long orderId, long amount, PaymentMethod method, Instant now) {
        return new Payment(null, orderId, amount, method, PaymentStatus.READY, null, null, now, null);
    }

    public static Payment reconstitute(Long id, Long orderId, long amount, PaymentMethod method,
                                       PaymentStatus status, String pgTransactionId, String failureReason,
                                       Instant requestedAt, Instant completedAt) {
        Objects.requireNonNull(id, "id는 필수입니다.");
        return new Payment(id, orderId, amount, method, status, pgTransactionId, failureReason,
                requestedAt, completedAt);
    }

    /** PG 응답을 반영한다. READY 에서만 가능하다. */
    public void complete(PaymentApproval approval, Instant now) {
        if (status != PaymentStatus.READY) {
            throw new InvalidPaymentStatusException(id, status);
        }
        if (approval.approved()) {
            if (approval.transactionId() == null || approval.transactionId().isBlank()) {
                throw new InvalidInputException("승인된 결제에는 transactionId가 필요합니다.");
            }
            this.status = PaymentStatus.APPROVED;
            this.pgTransactionId = approval.transactionId();
        } else {
            this.status = PaymentStatus.FAILED;
            this.failureReason = truncate(approval.failureReason());
        }
        this.completedAt = now;
    }

    public boolean isApproved() {
        return status == PaymentStatus.APPROVED;
    }

    public boolean isNew() {
        return id == null;
    }

    private static String truncate(String reason) {
        if (reason == null) {
            return "알 수 없는 사유";
        }
        return reason.length() > MAX_FAILURE_REASON_LENGTH ? reason.substring(0, MAX_FAILURE_REASON_LENGTH) : reason;
    }

    public Long getId() {
        return id;
    }

    public Long getOrderId() {
        return orderId;
    }

    public long getAmount() {
        return amount;
    }

    public PaymentMethod getMethod() {
        return method;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getPgTransactionId() {
        return pgTransactionId;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
