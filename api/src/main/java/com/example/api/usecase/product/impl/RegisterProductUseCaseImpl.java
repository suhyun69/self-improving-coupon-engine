package com.example.api.usecase.product.impl;

import com.example.api.product.application.ProductService;
import com.example.api.usecase.product.RegisterProductUseCase;
import com.example.api.usecase.product.dto.ProductAppResponse;
import com.example.api.usecase.product.dto.RegisterProductAppRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegisterProductUseCaseImpl implements RegisterProductUseCase {

    private final ProductService productService;

    public RegisterProductUseCaseImpl(ProductService productService) {
        this.productService = productService;
    }

    @Override
    @Transactional
    public ProductAppResponse register(RegisterProductAppRequest request) {
        return ProductAppResponse.from(productService.register(request.name(), request.price(), request.stock()));
    }
}
