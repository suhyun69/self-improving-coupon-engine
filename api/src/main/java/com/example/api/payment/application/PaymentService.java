package com.example.api.payment.application;

import com.example.api.payment.application.port.out.PaymentGatewayPort;
import com.example.api.payment.application.port.out.PaymentReconciliationPort;
import com.example.api.payment.application.port.out.PaymentRepositoryPort;
import com.example.api.payment.domain.AlreadyPaidException;
import com.example.api.payment.domain.Payment;
import com.example.api.payment.domain.PaymentMethod;
import com.example.api.payment.domain.PaymentNotFoundException;
import com.example.api.payment.domain.PaymentStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class PaymentService {

    private final PaymentRepositoryPort repository;
    private final PaymentGatewayPort gateway;
    private final PaymentReconciliationPort reconciliation;
    private final Clock clock;

    public PaymentService(PaymentRepositoryPort repository, PaymentGatewayPort gateway,
                          PaymentReconciliationPort reconciliation, Clock clock) {
        this.repository = repository;
        this.gateway = gateway;
        this.reconciliation = reconciliation;
        this.clock = clock;
    }

    /**
     * 결제를 만들고 PG 승인까지 요청한다. 승인 여부와 관계없이 결제 기록을 저장해 돌려준다.
     */
    public Payment pay(Long orderId, long amount, PaymentMethod method) {
        if (repository.existsByOrderIdAndStatus(orderId, PaymentStatus.APPROVED)) {
            throw new AlreadyPaidException(orderId);
        }
        Payment payment = repository.save(Payment.ready(orderId, amount, method, Instant.now(clock)));
        payment.complete(gateway.approve(payment), Instant.now(clock));
        Payment saved = repository.save(payment);
        // PG 승인은 롤백으로 되돌릴 수 없으므로, 이 트랜잭션이 실제로 커밋되는지 따로 지켜본다
        reconciliation.gatewayResponded(saved);
        return saved;
    }

    public Payment getById(Long paymentId) {
        return repository.findById(paymentId).orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }
}
