package com.example.api.controller.payment.dto;

import com.example.api.usecase.payment.dto.PayOrderAppRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

@Schema(description = "결제 요청")
public record PayOrderWebRequest(
        @Schema(example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "orderId는 필수입니다.")
        Long orderId,

        @Schema(example = "CARD", allowableValues = {"CARD", "BANK_TRANSFER", "EASY_PAY"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "method는 필수입니다.")
        @Pattern(regexp = "CARD|BANK_TRANSFER|EASY_PAY", message = "method는 CARD, BANK_TRANSFER, EASY_PAY 중 하나여야 합니다.")
        String method
) {
    public PayOrderAppRequest toAppRequest() {
        return new PayOrderAppRequest(orderId, method);
    }
}
