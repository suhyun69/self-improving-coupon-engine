package com.example.api.coupon.adapter.out.persistence;

import com.example.api.coupon.domain.IssuedCouponStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(name = "issued_coupon",
        uniqueConstraints = @UniqueConstraint(name = "uk_issued_coupon_coupon_member",
                columnNames = {"coupon_id", "member_id"}),
        indexes = @Index(name = "idx_issued_coupon_member", columnList = "member_id"))
public class IssuedCouponJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "coupon_id", nullable = false)
    private Long couponId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IssuedCouponStatus status;

    private Long usedOrderId;

    @Column(nullable = false, updatable = false)
    private Instant issuedAt;

    private Instant usedAt;

    /** 같은 쿠폰을 두 주문이 동시에 쓰는 것을 막는다. */
    @Version
    private long version;

    protected IssuedCouponJpaEntity() {
    }

    IssuedCouponJpaEntity(Long couponId, Long memberId, IssuedCouponStatus status, Instant issuedAt) {
        this.couponId = couponId;
        this.memberId = memberId;
        this.status = status;
        this.issuedAt = issuedAt;
    }

    void applyChanges(IssuedCouponStatus status, Long usedOrderId, Instant usedAt) {
        this.status = status;
        this.usedOrderId = usedOrderId;
        this.usedAt = usedAt;
    }

    Long getId() {
        return id;
    }

    Long getCouponId() {
        return couponId;
    }

    Long getMemberId() {
        return memberId;
    }

    IssuedCouponStatus getStatus() {
        return status;
    }

    Long getUsedOrderId() {
        return usedOrderId;
    }

    Instant getIssuedAt() {
        return issuedAt;
    }

    Instant getUsedAt() {
        return usedAt;
    }
}
