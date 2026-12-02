package com.example.api.product.application;

import com.example.api.common.page.PageQuery;
import com.example.api.common.page.PageResult;
import com.example.api.product.application.port.out.ProductRepositoryPort;
import com.example.api.product.domain.Product;
import com.example.api.product.domain.ProductNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ProductService {

    private final ProductRepositoryPort repository;
    private final Clock clock;

    public ProductService(ProductRepositoryPort repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public Product register(String name, long price, int stock) {
        return repository.save(Product.register(name, price, stock, Instant.now(clock)));
    }

    public Product getById(Long id) {
        return repository.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
    }

    public PageResult<Product> getAll(PageQuery pageQuery) {
        return repository.findAll(pageQuery);
    }

    public Product decreaseStock(Long productId, int quantity) {
        Product product = getById(productId);
        product.decreaseStock(quantity, Instant.now(clock));
        return repository.save(product);
    }

    public Product increaseStock(Long productId, int quantity) {
        Product product = getById(productId);
        product.increaseStock(quantity, Instant.now(clock));
        return repository.save(product);
    }
}
