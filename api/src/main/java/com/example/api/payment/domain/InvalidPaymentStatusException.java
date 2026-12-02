package com.example.api.payment.domain;

import com.example.api.common.exception.ConflictException;

public class InvalidPaymentStatusException extends ConflictException {

    public InvalidPaymentStatusException(Long paymentId, PaymentStatus current) {
        super(current + " 상태의 결제는 처리할 수 없습니다. paymentId=" + paymentId);
    }
}
