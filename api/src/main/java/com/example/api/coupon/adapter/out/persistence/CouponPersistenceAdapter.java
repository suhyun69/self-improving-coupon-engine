package com.example.api.coupon.adapter.out.persistence;

import com.example.api.coupon.application.port.out.CouponRepositoryPort;
import com.example.api.coupon.domain.Coupon;
import com.example.api.coupon.domain.CouponNotFoundException;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class CouponPersistenceAdapter implements CouponRepositoryPort {

    private final CouponJpaRepository jpaRepository;

    CouponPersistenceAdapter(CouponJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Coupon save(Coupon coupon) {
        CouponJpaEntity entity;
        if (coupon.isNew()) {
            entity = new CouponJpaEntity(coupon.getName(), coupon.getDiscountType(), coupon.getDiscountValue(),
                    coupon.getMaxDiscountAmount(), coupon.getMinOrderAmount(), coupon.getTotalQuantity(),
                    coupon.getIssuedQuantity(), coupon.getValidFrom(), coupon.getValidUntil(), coupon.getCreatedAt());
        } else {
            entity = jpaRepository.findById(coupon.getId())
                    .orElseThrow(() -> CouponNotFoundException.coupon(coupon.getId()));
            entity.applyIssuedQuantity(coupon.getIssuedQuantity());
        }
        return toDomain(jpaRepository.save(entity));
    }

    @Override
    public Optional<Coupon> findById(Long id) {
        return jpaRepository.findById(id).map(CouponPersistenceAdapter::toDomain);
    }

    private static Coupon toDomain(CouponJpaEntity e) {
        return Coupon.reconstitute(e.getId(), e.getName(), e.getDiscountType(), e.getDiscountValue(),
                e.getMaxDiscountAmount(), e.getMinOrderAmount(), e.getTotalQuantity(), e.getIssuedQuantity(),
                e.getValidFrom(), e.getValidUntil(), e.getCreatedAt());
    }
}
