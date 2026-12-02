package com.example.api.usecase.product.dto;

import com.example.api.product.domain.Product;

import java.time.Instant;

public record ProductAppResponse(Long id, String name, long price, int stock, String status,
                                 Instant createdAt, Instant updatedAt) {

    public static ProductAppResponse from(Product product) {
        return new ProductAppResponse(product.getId(), product.getName(), product.getPrice(),
                product.getStock(), product.getStatus().name(), product.getCreatedAt(), product.getUpdatedAt());
    }
}
