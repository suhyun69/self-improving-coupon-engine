package com.example.api.coupon.domain;

import com.example.api.common.exception.InvalidInputException;

import java.time.Instant;
import java.util.Objects;

/**
 * 회원에게 지급된 쿠폰 한 장. 회원과 주문은 식별자로만 참조한다.
 */
public class IssuedCoupon {

    private final Long id;
    private final Long couponId;
    private final Long memberId;
    private IssuedCouponStatus status;
    private Long usedOrderId;
    private final Instant issuedAt;
    private Instant usedAt;

    private IssuedCoupon(Long id, Long couponId, Long memberId, IssuedCouponStatus status,
                         Long usedOrderId, Instant issuedAt, Instant usedAt) {
        if (couponId == null || memberId == null) {
            throw new InvalidInputException("couponId, memberId는 필수입니다.");
        }
        this.id = id;
        this.couponId = couponId;
        this.memberId = memberId;
        this.status = Objects.requireNonNull(status, "status는 필수입니다.");
        this.usedOrderId = usedOrderId;
        this.issuedAt = Objects.requireNonNull(issuedAt, "issuedAt은 필수입니다.");
        this.usedAt = usedAt;
    }

    public static IssuedCoupon issue(Long couponId, Long memberId, Instant now) {
        return new IssuedCoupon(null, couponId, memberId, IssuedCouponStatus.ISSUED, null, now, null);
    }

    public static IssuedCoupon reconstitute(Long id, Long couponId, Long memberId, IssuedCouponStatus status,
                                            Long usedOrderId, Instant issuedAt, Instant usedAt) {
        Objects.requireNonNull(id, "id는 필수입니다.");
        return new IssuedCoupon(id, couponId, memberId, status, usedOrderId, issuedAt, usedAt);
    }

    /** 이 회원이 쓸 수 있는 상태인지 확인한다. */
    public void requireUsableBy(Long memberId) {
        if (!this.memberId.equals(memberId)) {
            throw new CouponUnavailableException("본인에게 지급된 쿠폰이 아닙니다. issuedCouponId=" + id);
        }
        if (status != IssuedCouponStatus.ISSUED) {
            throw new CouponUnavailableException("이미 사용한 쿠폰입니다. issuedCouponId=" + id);
        }
    }

    public void use(Long memberId, Long orderId, Instant now) {
        requireUsableBy(memberId);
        this.status = IssuedCouponStatus.USED;
        this.usedOrderId = Objects.requireNonNull(orderId, "orderId는 필수입니다.");
        this.usedAt = now;
    }

    /** 주문 취소 시 사용을 되돌린다. */
    public void restore() {
        if (status != IssuedCouponStatus.USED) {
            throw new CouponUnavailableException("사용하지 않은 쿠폰은 되돌릴 수 없습니다. issuedCouponId=" + id);
        }
        this.status = IssuedCouponStatus.ISSUED;
        this.usedOrderId = null;
        this.usedAt = null;
    }

    public boolean isNew() {
        return id == null;
    }

    public Long getId() {
        return id;
    }

    public Long getCouponId() {
        return couponId;
    }

    public Long getMemberId() {
        return memberId;
    }

    public IssuedCouponStatus getStatus() {
        return status;
    }

    public Long getUsedOrderId() {
        return usedOrderId;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public Instant getUsedAt() {
        return usedAt;
    }
}
