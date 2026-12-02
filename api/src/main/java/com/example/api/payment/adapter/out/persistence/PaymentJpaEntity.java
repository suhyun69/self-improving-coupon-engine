package com.example.api.payment.adapter.out.persistence;

import com.example.api.payment.domain.PaymentMethod;
import com.example.api.payment.domain.PaymentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "payment", indexes = @Index(name = "idx_payment_order", columnList = "order_id"))
public class PaymentJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(nullable = false)
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMethod method;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Column(length = 100)
    private String pgTransactionId;

    @Column(length = 200)
    private String failureReason;

    @Column(nullable = false, updatable = false)
    private Instant requestedAt;

    private Instant completedAt;

    protected PaymentJpaEntity() {
    }

    PaymentJpaEntity(Long orderId, long amount, PaymentMethod method, PaymentStatus status, Instant requestedAt) {
        this.orderId = orderId;
        this.amount = amount;
        this.method = method;
        this.status = status;
        this.requestedAt = requestedAt;
    }

    void applyResult(PaymentStatus status, String pgTransactionId, String failureReason, Instant completedAt) {
        this.status = status;
        this.pgTransactionId = pgTransactionId;
        this.failureReason = failureReason;
        this.completedAt = completedAt;
    }

    Long getId() {
        return id;
    }

    Long getOrderId() {
        return orderId;
    }

    long getAmount() {
        return amount;
    }

    PaymentMethod getMethod() {
        return method;
    }

    PaymentStatus getStatus() {
        return status;
    }

    String getPgTransactionId() {
        return pgTransactionId;
    }

    String getFailureReason() {
        return failureReason;
    }

    Instant getRequestedAt() {
        return requestedAt;
    }

    Instant getCompletedAt() {
        return completedAt;
    }
}
