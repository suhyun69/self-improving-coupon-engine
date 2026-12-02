package com.example.api.product.application.port.out;

import com.example.api.common.page.PageQuery;
import com.example.api.common.page.PageResult;
import com.example.api.product.domain.Product;

import java.util.Optional;

public interface ProductRepositoryPort {

    Product save(Product product);

    Optional<Product> findById(Long id);

    PageResult<Product> findAll(PageQuery pageQuery);
}
