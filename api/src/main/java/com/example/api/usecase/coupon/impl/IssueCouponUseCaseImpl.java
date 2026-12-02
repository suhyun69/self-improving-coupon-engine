package com.example.api.usecase.coupon.impl;

import com.example.api.coupon.application.CouponService;
import com.example.api.member.application.MemberService;
import com.example.api.usecase.coupon.IssueCouponUseCase;
import com.example.api.usecase.coupon.dto.IssueCouponAppRequest;
import com.example.api.usecase.coupon.dto.IssuedCouponAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IssueCouponUseCaseImpl implements IssueCouponUseCase {

    private final MemberService memberService;
    private final CouponService couponService;

    public IssueCouponUseCaseImpl(MemberService memberService, CouponService couponService) {
        this.memberService = memberService;
        this.couponService = couponService;
    }

    @Override
    @Transactional
    public IssuedCouponAppResponse issue(IssueCouponAppRequest request) {
        memberService.ensureExists(request.memberId());
        return IssuedCouponAppResponse.from(couponService.issue(request.couponId(), request.memberId()));
    }
}
