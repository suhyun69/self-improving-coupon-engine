package com.example.api.payment.domain;

import com.example.api.common.exception.ConflictException;

public class AlreadyPaidException extends ConflictException {

    public AlreadyPaidException(Long orderId) {
        super("이미 결제가 승인된 주문입니다. orderId=" + orderId);
    }
}
