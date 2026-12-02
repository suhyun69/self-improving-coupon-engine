package com.example.api.product.domain;

public enum ProductStatus {
    /** 판매 중. */
    ON_SALE,
    /** 재고 소진. 재고가 다시 들어오면 ON_SALE 로 돌아간다. */
    SOLD_OUT
}
