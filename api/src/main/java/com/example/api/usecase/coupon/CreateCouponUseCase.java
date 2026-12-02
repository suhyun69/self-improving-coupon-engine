package com.example.api.usecase.coupon;

import com.example.api.usecase.coupon.dto.CouponAppResponse;
import com.example.api.usecase.coupon.dto.CreateCouponAppRequest;

/** 쿠폰 발행(정책 생성). */
public interface CreateCouponUseCase {

    CouponAppResponse create(CreateCouponAppRequest request);
}
