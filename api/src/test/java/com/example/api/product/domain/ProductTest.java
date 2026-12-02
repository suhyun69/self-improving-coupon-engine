package com.example.api.product.domain;

import com.example.api.common.exception.InvalidInputException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    @DisplayName("재고가 0으로 등록되면 SOLD_OUT, 아니면 ON_SALE")
    void statusFollowsStock() {
        assertThat(Product.register("A", 1000, 0, NOW).getStatus()).isEqualTo(ProductStatus.SOLD_OUT);
        assertThat(Product.register("A", 1000, 3, NOW).getStatus()).isEqualTo(ProductStatus.ON_SALE);
    }

    @Test
    @DisplayName("재고를 다 쓰면 SOLD_OUT, 다시 채우면 ON_SALE")
    void decreaseAndIncrease() {
        Product product = Product.register("A", 1000, 2, NOW);

        product.decreaseStock(2, NOW);
        assertThat(product.getStock()).isZero();
        assertThat(product.getStatus()).isEqualTo(ProductStatus.SOLD_OUT);

        product.increaseStock(1, NOW);
        assertThat(product.getStock()).isEqualTo(1);
        assertThat(product.getStatus()).isEqualTo(ProductStatus.ON_SALE);
    }

    @Test
    @DisplayName("재고보다 많이 차감하면 InsufficientStockException, 재고는 그대로")
    void insufficientStock() {
        Product product = Product.register("A", 1000, 1, NOW);

        assertThatThrownBy(() -> product.decreaseStock(2, NOW)).isInstanceOf(InsufficientStockException.class);
        assertThat(product.getStock()).isEqualTo(1);
    }

    @Test
    @DisplayName("가격은 1 이상, 수량은 1 이상")
    void invariants() {
        assertThatThrownBy(() -> Product.register("A", 0, 1, NOW)).isInstanceOf(InvalidInputException.class);
        Product product = Product.register("A", 1000, 1, NOW);
        assertThatThrownBy(() -> product.decreaseStock(0, NOW)).isInstanceOf(InvalidInputException.class);
    }
}
