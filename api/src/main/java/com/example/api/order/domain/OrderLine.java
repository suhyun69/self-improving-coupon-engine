package com.example.api.order.domain;

import com.example.api.common.exception.InvalidInputException;

/**
 * 주문 상품 한 줄. 상품명과 단가는 주문 시점 값을 복사해 둔다(스냅샷).
 * 이후 상품 가격이 바뀌어도 주문 금액은 변하지 않는다.
 */
public record OrderLine(Long productId, String productName, long unitPrice, int quantity) {

    public OrderLine {
        if (productId == null) {
            throw new InvalidInputException("productId는 필수입니다.");
        }
        if (productName == null || productName.isBlank()) {
            throw new InvalidInputException("productName은 필수입니다.");
        }
        if (unitPrice < 1) {
            throw new InvalidInputException("unitPrice는 1 이상이어야 합니다.");
        }
        if (quantity < 1) {
            throw new InvalidInputException("quantity는 1 이상이어야 합니다.");
        }
    }

    public long amount() {
        return Math.multiplyExact(unitPrice, (long) quantity);
    }
}
