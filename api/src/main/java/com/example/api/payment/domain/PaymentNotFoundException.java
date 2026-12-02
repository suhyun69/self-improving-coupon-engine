package com.example.api.payment.domain;

import com.example.api.common.exception.NotFoundException;

public class PaymentNotFoundException extends NotFoundException {

    public PaymentNotFoundException(Long id) {
        super("결제를 찾을 수 없습니다. id=" + id);
    }
}
