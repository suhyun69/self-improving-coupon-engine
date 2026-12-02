package com.example.api.payment.domain;

/**
 * PG 승인 요청의 결과. PG 종류와 무관한 표현이다.
 */
public record PaymentApproval(boolean approved, String transactionId, String failureReason) {

    public static PaymentApproval success(String transactionId) {
        return new PaymentApproval(true, transactionId, null);
    }

    public static PaymentApproval failure(String failureReason) {
        return new PaymentApproval(false, null, failureReason);
    }
}
