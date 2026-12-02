package com.example.api.usecase.product;

import com.example.api.common.page.PageQuery;
import com.example.api.common.page.PageResult;
import com.example.api.usecase.product.dto.ProductAppResponse;

public interface ReadProductUseCase {

    PageResult<ProductAppResponse> readAll(PageQuery pageQuery);

    ProductAppResponse readById(Long id);
}
