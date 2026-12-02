package com.example.api.product.domain;

import com.example.api.common.exception.ConflictException;

public class InsufficientStockException extends ConflictException {

    public InsufficientStockException(Long productId, int stock, int requested) {
        super("재고가 부족합니다. productId=" + productId + ", stock=" + stock + ", requested=" + requested);
    }
}
