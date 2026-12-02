package com.example.api.payment.adapter.out.pg;

import com.example.api.common.logging.ExternalSystem;
import com.example.api.payment.application.port.out.PaymentGatewayPort;
import com.example.api.payment.domain.Payment;
import com.example.api.payment.domain.PaymentApproval;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 가짜 PG. 실제 외부 호출 없이 바로 승인한다.
 *
 * <p>거절 흐름을 재현할 수 있도록 {@link #LIMIT_AMOUNT} 를 넘는 금액은 "한도 초과"로 거절한다.
 * 실제 PG를 붙일 때는 이 클래스를 대체하는 어댑터를 만든다.
 */
@Component
@ExternalSystem("PG")
public class FakePaymentGatewayAdapter implements PaymentGatewayPort {

    public static final long LIMIT_AMOUNT = 5_000_000L;

    @Override
    public PaymentApproval approve(Payment payment) {
        if (payment.getAmount() > LIMIT_AMOUNT) {
            return PaymentApproval.failure("한도 초과 (fake PG 한도 " + LIMIT_AMOUNT + "원)");
        }
        return PaymentApproval.success("FAKE-" + UUID.randomUUID());
    }
}
