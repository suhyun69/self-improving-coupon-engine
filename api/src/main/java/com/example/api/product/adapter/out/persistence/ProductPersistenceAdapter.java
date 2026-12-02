package com.example.api.product.adapter.out.persistence;

import com.example.api.common.page.PageQuery;
import com.example.api.common.page.PageResult;
import com.example.api.product.application.port.out.ProductRepositoryPort;
import com.example.api.product.domain.Product;
import com.example.api.product.domain.ProductNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class ProductPersistenceAdapter implements ProductRepositoryPort {

    private final ProductJpaRepository jpaRepository;

    ProductPersistenceAdapter(ProductJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Product save(Product product) {
        ProductJpaEntity entity;
        if (product.isNew()) {
            entity = new ProductJpaEntity(product.getName(), product.getPrice(), product.getStock(),
                    product.getStatus(), product.getCreatedAt(), product.getUpdatedAt());
        } else {
            // 같은 트랜잭션에서 먼저 읽은 엔티티가 반환되므로 @Version 비교 기준은 최초 조회 시점이다.
            entity = jpaRepository.findById(product.getId())
                    .orElseThrow(() -> new ProductNotFoundException(product.getId()));
            entity.applyChanges(product.getStock(), product.getStatus(), product.getUpdatedAt());
        }
        return toDomain(jpaRepository.save(entity));
    }

    @Override
    public Optional<Product> findById(Long id) {
        return jpaRepository.findById(id).map(ProductPersistenceAdapter::toDomain);
    }

    @Override
    public PageResult<Product> findAll(PageQuery pageQuery) {
        Page<ProductJpaEntity> page = jpaRepository.findAll(
                PageRequest.of(pageQuery.page(), pageQuery.size(), Sort.by(Sort.Direction.ASC, "id")));
        return PageResult.of(page.getContent().stream().map(ProductPersistenceAdapter::toDomain).toList(),
                pageQuery.page(), pageQuery.size(), page.getTotalElements());
    }

    private static Product toDomain(ProductJpaEntity e) {
        return Product.reconstitute(e.getId(), e.getName(), e.getPrice(), e.getStock(), e.getStatus(),
                e.getCreatedAt(), e.getUpdatedAt());
    }
}
