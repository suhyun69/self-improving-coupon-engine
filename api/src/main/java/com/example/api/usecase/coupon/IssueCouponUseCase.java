package com.example.api.usecase.coupon;

import com.example.api.usecase.coupon.dto.IssueCouponAppRequest;
import com.example.api.usecase.coupon.dto.IssuedCouponAppResponse;

/** 쿠폰 지급. 회원 존재 확인(member) + 발급(coupon) 두 도메인을 조율한다. */
public interface IssueCouponUseCase {

    IssuedCouponAppResponse issue(IssueCouponAppRequest request);
}
