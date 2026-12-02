package com.example.api.usecase.payment;

import com.example.api.usecase.payment.dto.PaymentAppResponse;

public interface ReadPaymentUseCase {

    PaymentAppResponse readById(Long paymentId);
}
