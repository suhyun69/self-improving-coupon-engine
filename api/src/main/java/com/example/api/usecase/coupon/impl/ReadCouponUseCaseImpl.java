package com.example.api.usecase.coupon.impl;

import com.example.api.coupon.application.CouponService;
import com.example.api.member.application.MemberService;
import com.example.api.usecase.coupon.ReadCouponUseCase;
import com.example.api.usecase.coupon.dto.CouponAppResponse;
import com.example.api.usecase.coupon.dto.IssuedCouponAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class ReadCouponUseCaseImpl implements ReadCouponUseCase {

    private final MemberService memberService;
    private final CouponService couponService;

    public ReadCouponUseCaseImpl(MemberService memberService, CouponService couponService) {
        this.memberService = memberService;
        this.couponService = couponService;
    }

    @Override
    public CouponAppResponse readById(Long couponId) {
        return CouponAppResponse.from(couponService.getById(couponId));
    }

    @Override
    public List<IssuedCouponAppResponse> readIssuedCoupons(Long memberId) {
        memberService.ensureExists(memberId);
        return couponService.getIssuedCoupons(memberId).stream()
                .map(IssuedCouponAppResponse::from)
                .toList();
    }
}
