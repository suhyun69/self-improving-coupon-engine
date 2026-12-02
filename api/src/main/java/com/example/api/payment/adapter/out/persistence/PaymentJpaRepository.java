package com.example.api.payment.adapter.out.persistence;

import com.example.api.payment.domain.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

interface PaymentJpaRepository extends JpaRepository<PaymentJpaEntity, Long> {

    boolean existsByOrderIdAndStatus(Long orderId, PaymentStatus status);
}
