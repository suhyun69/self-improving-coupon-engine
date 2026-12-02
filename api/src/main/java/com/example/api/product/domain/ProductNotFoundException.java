package com.example.api.product.domain;

import com.example.api.common.exception.NotFoundException;

public class ProductNotFoundException extends NotFoundException {

    public ProductNotFoundException(Long id) {
        super("상품을 찾을 수 없습니다. id=" + id);
    }
}
