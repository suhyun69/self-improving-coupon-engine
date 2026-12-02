package com.example.api.usecase.payment.dto;

public record PayOrderAppRequest(Long orderId, String method) {
}
