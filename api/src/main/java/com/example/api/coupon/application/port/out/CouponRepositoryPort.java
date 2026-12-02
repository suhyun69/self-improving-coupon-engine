package com.example.api.coupon.application.port.out;

import com.example.api.coupon.domain.Coupon;

import java.util.Optional;

public interface CouponRepositoryPort {

    Coupon save(Coupon coupon);

    Optional<Coupon> findById(Long id);
}
