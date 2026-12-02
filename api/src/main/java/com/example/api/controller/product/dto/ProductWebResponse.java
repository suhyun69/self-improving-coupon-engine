package com.example.api.controller.product.dto;

import com.example.api.usecase.product.dto.ProductAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "상품")
public record ProductWebResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "무선 키보드") String name,
        @Schema(example = "50000") long price,
        @Schema(example = "100") int stock,
        @Schema(example = "ON_SALE", allowableValues = {"ON_SALE", "SOLD_OUT"}) String status,
        Instant createdAt,
        Instant updatedAt
) {
    public static ProductWebResponse from(ProductAppResponse r) {
        return new ProductWebResponse(r.id(), r.name(), r.price(), r.stock(), r.status(),
                r.createdAt(), r.updatedAt());
    }
}
