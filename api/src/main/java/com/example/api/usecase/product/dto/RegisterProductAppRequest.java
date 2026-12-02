package com.example.api.usecase.product.dto;

public record RegisterProductAppRequest(String name, long price, int stock) {
}
