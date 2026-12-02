package com.example.api.usecase.coupon;

import com.example.api.usecase.coupon.dto.CouponAppResponse;
import com.example.api.usecase.coupon.dto.IssuedCouponAppResponse;

import java.util.List;

public interface ReadCouponUseCase {

    CouponAppResponse readById(Long couponId);

    List<IssuedCouponAppResponse> readIssuedCoupons(Long memberId);
}
