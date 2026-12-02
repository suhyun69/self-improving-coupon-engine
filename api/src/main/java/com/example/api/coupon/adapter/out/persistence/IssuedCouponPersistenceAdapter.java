package com.example.api.coupon.adapter.out.persistence;

import com.example.api.coupon.application.port.out.IssuedCouponRepositoryPort;
import com.example.api.coupon.domain.CouponNotFoundException;
import com.example.api.coupon.domain.IssuedCoupon;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
public class IssuedCouponPersistenceAdapter implements IssuedCouponRepositoryPort {

    private final IssuedCouponJpaRepository jpaRepository;

    IssuedCouponPersistenceAdapter(IssuedCouponJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public IssuedCoupon save(IssuedCoupon issuedCoupon) {
        IssuedCouponJpaEntity entity;
        if (issuedCoupon.isNew()) {
            entity = new IssuedCouponJpaEntity(issuedCoupon.getCouponId(), issuedCoupon.getMemberId(),
                    issuedCoupon.getStatus(), issuedCoupon.getIssuedAt());
        } else {
            entity = jpaRepository.findById(issuedCoupon.getId())
                    .orElseThrow(() -> CouponNotFoundException.issued(issuedCoupon.getId()));
        }
        entity.applyChanges(issuedCoupon.getStatus(), issuedCoupon.getUsedOrderId(), issuedCoupon.getUsedAt());
        return toDomain(jpaRepository.save(entity));
    }

    @Override
    public Optional<IssuedCoupon> findById(Long id) {
        return jpaRepository.findById(id).map(IssuedCouponPersistenceAdapter::toDomain);
    }

    @Override
    public boolean existsByCouponIdAndMemberId(Long couponId, Long memberId) {
        return jpaRepository.existsByCouponIdAndMemberId(couponId, memberId);
    }

    @Override
    public List<IssuedCoupon> findByMemberId(Long memberId) {
        return jpaRepository.findByMemberIdOrderByIdAsc(memberId).stream()
                .map(IssuedCouponPersistenceAdapter::toDomain)
                .toList();
    }

    private static IssuedCoupon toDomain(IssuedCouponJpaEntity e) {
        return IssuedCoupon.reconstitute(e.getId(), e.getCouponId(), e.getMemberId(), e.getStatus(),
                e.getUsedOrderId(), e.getIssuedAt(), e.getUsedAt());
    }
}
