package com.example.api.payment.application.port.out;

import com.example.api.payment.domain.Payment;
import com.example.api.payment.domain.PaymentApproval;

/**
 * 외부 PG 승인 요청. 실제 PG 연동은 이 포트의 어댑터만 바꾸면 된다.
 *
 * <p>거절은 예외가 아니라 {@link PaymentApproval#failure(String)} 로 돌려준다.
 * 거절 기록을 남겨야 하므로 트랜잭션을 롤백시키면 안 되기 때문이다.
 */
public interface PaymentGatewayPort {

    PaymentApproval approve(Payment payment);
}
