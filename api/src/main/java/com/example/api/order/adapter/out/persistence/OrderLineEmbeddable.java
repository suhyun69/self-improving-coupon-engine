package com.example.api.order.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class OrderLineEmbeddable {

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false, length = 100)
    private String productName;

    @Column(nullable = false)
    private long unitPrice;

    @Column(nullable = false)
    private int quantity;

    protected OrderLineEmbeddable() {
    }

    OrderLineEmbeddable(Long productId, String productName, long unitPrice, int quantity) {
        this.productId = productId;
        this.productName = productName;
        this.unitPrice = unitPrice;
        this.quantity = quantity;
    }

    Long getProductId() {
        return productId;
    }

    String getProductName() {
        return productName;
    }

    long getUnitPrice() {
        return unitPrice;
    }

    int getQuantity() {
        return quantity;
    }
}
