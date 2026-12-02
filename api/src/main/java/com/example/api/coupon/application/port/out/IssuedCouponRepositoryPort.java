package com.example.api.coupon.application.port.out;

import com.example.api.coupon.domain.IssuedCoupon;

import java.util.List;
import java.util.Optional;

public interface IssuedCouponRepositoryPort {

    IssuedCoupon save(IssuedCoupon issuedCoupon);

    Optional<IssuedCoupon> findById(Long id);

    boolean existsByCouponIdAndMemberId(Long couponId, Long memberId);

    /** id 오름차순. */
    List<IssuedCoupon> findByMemberId(Long memberId);
}
