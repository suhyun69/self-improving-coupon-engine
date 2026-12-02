package com.example.api.controller.payment.dto;

import com.example.api.usecase.payment.dto.PaymentAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "결제")
public record PaymentWebResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "1") Long orderId,
        @Schema(example = "95000") long amount,
        @Schema(example = "CARD") String method,
        @Schema(example = "APPROVED", allowableValues = {"READY", "APPROVED", "FAILED"}) String status,
        @Schema(example = "FAKE-3f1c...") String pgTransactionId,
        @Schema(description = "거절 사유. 승인이면 null") String failureReason,
        Instant requestedAt,
        Instant completedAt
) {
    public static PaymentWebResponse from(PaymentAppResponse r) {
        return new PaymentWebResponse(r.id(), r.orderId(), r.amount(), r.method(), r.status(),
                r.pgTransactionId(), r.failureReason(), r.requestedAt(), r.completedAt());
    }
}
