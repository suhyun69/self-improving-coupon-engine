package com.example.api.usecase.product;

import com.example.api.usecase.product.dto.ProductAppResponse;
import com.example.api.usecase.product.dto.RegisterProductAppRequest;

/** 상품 등록. */
public interface RegisterProductUseCase {

    ProductAppResponse register(RegisterProductAppRequest request);
}
