package com.example.api.usecase.payment.impl;

import com.example.api.payment.application.PaymentService;
import com.example.api.usecase.payment.ReadPaymentUseCase;
import com.example.api.usecase.payment.dto.PaymentAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReadPaymentUseCaseImpl implements ReadPaymentUseCase {

    private final PaymentService paymentService;

    public ReadPaymentUseCaseImpl(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentAppResponse readById(Long paymentId) {
        return PaymentAppResponse.from(paymentService.getById(paymentId));
    }
}
