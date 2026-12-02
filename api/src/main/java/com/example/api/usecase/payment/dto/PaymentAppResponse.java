package com.example.api.usecase.payment.dto;

import com.example.api.payment.domain.Payment;

import java.time.Instant;

public record PaymentAppResponse(
        Long id,
        Long orderId,
        long amount,
        String method,
        String status,
        String pgTransactionId,
        String failureReason,
        Instant requestedAt,
        Instant completedAt
) {
    public static PaymentAppResponse from(Payment p) {
        return new PaymentAppResponse(p.getId(), p.getOrderId(), p.getAmount(), p.getMethod().name(),
                p.getStatus().name(), p.getPgTransactionId(), p.getFailureReason(),
                p.getRequestedAt(), p.getCompletedAt());
    }
}
