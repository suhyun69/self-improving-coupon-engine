package com.example.api.payment.application.port.out;

import com.example.api.payment.domain.Payment;
import com.example.api.payment.domain.PaymentStatus;

import java.util.Optional;

public interface PaymentRepositoryPort {

    Payment save(Payment payment);

    Optional<Payment> findById(Long id);

    boolean existsByOrderIdAndStatus(Long orderId, PaymentStatus status);
}
