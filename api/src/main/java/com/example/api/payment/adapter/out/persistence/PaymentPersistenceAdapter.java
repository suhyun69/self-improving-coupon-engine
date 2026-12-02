package com.example.api.payment.adapter.out.persistence;

import com.example.api.payment.application.port.out.PaymentRepositoryPort;
import com.example.api.payment.domain.Payment;
import com.example.api.payment.domain.PaymentNotFoundException;
import com.example.api.payment.domain.PaymentStatus;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class PaymentPersistenceAdapter implements PaymentRepositoryPort {

    private final PaymentJpaRepository jpaRepository;

    PaymentPersistenceAdapter(PaymentJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Payment save(Payment payment) {
        PaymentJpaEntity entity;
        if (payment.isNew()) {
            entity = new PaymentJpaEntity(payment.getOrderId(), payment.getAmount(), payment.getMethod(),
                    payment.getStatus(), payment.getRequestedAt());
        } else {
            entity = jpaRepository.findById(payment.getId())
                    .orElseThrow(() -> new PaymentNotFoundException(payment.getId()));
        }
        entity.applyResult(payment.getStatus(), payment.getPgTransactionId(), payment.getFailureReason(),
                payment.getCompletedAt());
        return toDomain(jpaRepository.save(entity));
    }

    @Override
    public Optional<Payment> findById(Long id) {
        return jpaRepository.findById(id).map(PaymentPersistenceAdapter::toDomain);
    }

    @Override
    public boolean existsByOrderIdAndStatus(Long orderId, PaymentStatus status) {
        return jpaRepository.existsByOrderIdAndStatus(orderId, status);
    }

    private static Payment toDomain(PaymentJpaEntity e) {
        return Payment.reconstitute(e.getId(), e.getOrderId(), e.getAmount(), e.getMethod(), e.getStatus(),
                e.getPgTransactionId(), e.getFailureReason(), e.getRequestedAt(), e.getCompletedAt());
    }
}
