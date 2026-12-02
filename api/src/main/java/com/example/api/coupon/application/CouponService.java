package com.example.api.coupon.application;

import com.example.api.coupon.application.port.out.CouponRepositoryPort;
import com.example.api.coupon.application.port.out.IssuedCouponRepositoryPort;
import com.example.api.coupon.domain.Coupon;
import com.example.api.coupon.domain.CouponNotFoundException;
import com.example.api.coupon.domain.CouponUnavailableException;
import com.example.api.coupon.domain.DiscountType;
import com.example.api.coupon.domain.IssuedCoupon;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * 쿠폰 발행(정책 생성), 지급, 할인 계산, 사용/복구를 맡는다.
 * 회원 존재 여부나 주문 상태는 모른다. 그 확인은 유스케이스가 다른 도메인 서비스로 한다.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class CouponService {

    private final CouponRepositoryPort couponRepository;
    private final IssuedCouponRepositoryPort issuedCouponRepository;
    private final Clock clock;

    public CouponService(CouponRepositoryPort couponRepository,
                         IssuedCouponRepositoryPort issuedCouponRepository,
                         Clock clock) {
        this.couponRepository = couponRepository;
        this.issuedCouponRepository = issuedCouponRepository;
        this.clock = clock;
    }

    public Coupon create(String name, DiscountType discountType, long discountValue, Long maxDiscountAmount,
                         long minOrderAmount, int totalQuantity, Instant validFrom, Instant validUntil) {
        Coupon coupon = Coupon.create(name, discountType, discountValue, maxDiscountAmount, minOrderAmount,
                totalQuantity, validFrom, validUntil, Instant.now(clock));
        return couponRepository.save(coupon);
    }

    public Coupon getById(Long couponId) {
        return couponRepository.findById(couponId).orElseThrow(() -> CouponNotFoundException.coupon(couponId));
    }

    /** 회원 한 명에게 한 장 지급한다. 같은 쿠폰은 회원당 한 장까지. */
    public IssuedCoupon issue(Long couponId, Long memberId) {
        Coupon coupon = getById(couponId);
        if (issuedCouponRepository.existsByCouponIdAndMemberId(couponId, memberId)) {
            throw new CouponUnavailableException(
                    "이미 지급받은 쿠폰입니다. couponId=" + couponId + ", memberId=" + memberId);
        }
        Instant now = Instant.now(clock);
        coupon.issue(now);
        couponRepository.save(coupon);
        return issuedCouponRepository.save(IssuedCoupon.issue(couponId, memberId, now));
    }

    public List<IssuedCoupon> getIssuedCoupons(Long memberId) {
        return issuedCouponRepository.findByMemberId(memberId);
    }

    public IssuedCoupon getIssuedCoupon(Long issuedCouponId) {
        return issuedCouponRepository.findById(issuedCouponId)
                .orElseThrow(() -> CouponNotFoundException.issued(issuedCouponId));
    }

    /** 주문 전에 할인액을 계산한다. 소유자·사용 여부·기간·최소 주문 금액을 모두 확인한다. */
    public long calculateDiscount(Long issuedCouponId, Long memberId, long orderAmount) {
        IssuedCoupon issuedCoupon = getIssuedCoupon(issuedCouponId);
        issuedCoupon.requireUsableBy(memberId);
        return getById(issuedCoupon.getCouponId()).calculateDiscount(orderAmount, Instant.now(clock));
    }

    public IssuedCoupon use(Long issuedCouponId, Long memberId, Long orderId) {
        IssuedCoupon issuedCoupon = getIssuedCoupon(issuedCouponId);
        issuedCoupon.use(memberId, orderId, Instant.now(clock));
        return issuedCouponRepository.save(issuedCoupon);
    }

    public IssuedCoupon restore(Long issuedCouponId) {
        IssuedCoupon issuedCoupon = getIssuedCoupon(issuedCouponId);
        issuedCoupon.restore();
        return issuedCouponRepository.save(issuedCoupon);
    }
}
