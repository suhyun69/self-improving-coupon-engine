package com.example.api.coupon.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface IssuedCouponJpaRepository extends JpaRepository<IssuedCouponJpaEntity, Long> {

    boolean existsByCouponIdAndMemberId(Long couponId, Long memberId);

    List<IssuedCouponJpaEntity> findByMemberIdOrderByIdAsc(Long memberId);
}
