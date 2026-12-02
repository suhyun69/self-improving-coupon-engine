package com.example.api.usecase.product.impl;

import com.example.api.common.page.PageQuery;
import com.example.api.common.page.PageResult;
import com.example.api.product.application.ProductService;
import com.example.api.usecase.product.ReadProductUseCase;
import com.example.api.usecase.product.dto.ProductAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ReadProductUseCaseImpl implements ReadProductUseCase {

    private final ProductService productService;

    public ReadProductUseCaseImpl(ProductService productService) {
        this.productService = productService;
    }

    @Override
    public PageResult<ProductAppResponse> readAll(PageQuery pageQuery) {
        return productService.getAll(pageQuery).map(ProductAppResponse::from);
    }

    @Override
    public ProductAppResponse readById(Long id) {
        return ProductAppResponse.from(productService.getById(id));
    }
}
