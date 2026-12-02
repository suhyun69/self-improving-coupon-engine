package com.example.api.usecase.coupon.impl;

import com.example.api.common.exception.InvalidInputException;
import com.example.api.coupon.application.CouponService;
import com.example.api.coupon.domain.DiscountType;
import com.example.api.usecase.coupon.CreateCouponUseCase;
import com.example.api.usecase.coupon.dto.CouponAppResponse;
import com.example.api.usecase.coupon.dto.CreateCouponAppRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreateCouponUseCaseImpl implements CreateCouponUseCase {

    private final CouponService couponService;

    public CreateCouponUseCaseImpl(CouponService couponService) {
        this.couponService = couponService;
    }

    @Override
    @Transactional
    public CouponAppResponse create(CreateCouponAppRequest r) {
        return CouponAppResponse.from(couponService.create(r.name(), toDiscountType(r.discountType()), r.discountValue(),
                r.maxDiscountAmount(), r.minOrderAmount(), r.totalQuantity(), r.validFrom(), r.validUntil()));
    }

    /** 웹 계층은 도메인 enum 을 모르므로 문자열로 받아 여기서 바꾼다. */
    private static DiscountType toDiscountType(String value) {
        try {
            return DiscountType.valueOf(value);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new InvalidInputException("discountType이 올바르지 않습니다. value=" + value);
        }
    }
}
