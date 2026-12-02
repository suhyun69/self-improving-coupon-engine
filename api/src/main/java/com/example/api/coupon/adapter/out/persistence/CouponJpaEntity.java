package com.example.api.coupon.adapter.out.persistence;

import com.example.api.coupon.domain.DiscountType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

/** {@code @Version} 으로 발급 수량 동시 증가를 막는다. */
@Entity
@Table(name = "coupon")
public class CouponJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DiscountType discountType;

    @Column(nullable = false)
    private long discountValue;

    private Long maxDiscountAmount;

    @Column(nullable = false)
    private long minOrderAmount;

    @Column(nullable = false)
    private int totalQuantity;

    @Column(nullable = false)
    private int issuedQuantity;

    @Column(nullable = false)
    private Instant validFrom;

    @Column(nullable = false)
    private Instant validUntil;

    @Version
    private long version;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected CouponJpaEntity() {
    }

    CouponJpaEntity(String name, DiscountType discountType, long discountValue, Long maxDiscountAmount,
                    long minOrderAmount, int totalQuantity, int issuedQuantity,
                    Instant validFrom, Instant validUntil, Instant createdAt) {
        this.name = name;
        this.discountType = discountType;
        this.discountValue = discountValue;
        this.maxDiscountAmount = maxDiscountAmount;
        this.minOrderAmount = minOrderAmount;
        this.totalQuantity = totalQuantity;
        this.issuedQuantity = issuedQuantity;
        this.validFrom = validFrom;
        this.validUntil = validUntil;
        this.createdAt = createdAt;
    }

    void applyIssuedQuantity(int issuedQuantity) {
        this.issuedQuantity = issuedQuantity;
    }

    Long getId() {
        return id;
    }

    String getName() {
        return name;
    }

    DiscountType getDiscountType() {
        return discountType;
    }

    long getDiscountValue() {
        return discountValue;
    }

    Long getMaxDiscountAmount() {
        return maxDiscountAmount;
    }

    long getMinOrderAmount() {
        return minOrderAmount;
    }

    int getTotalQuantity() {
        return totalQuantity;
    }

    int getIssuedQuantity() {
        return issuedQuantity;
    }

    Instant getValidFrom() {
        return validFrom;
    }

    Instant getValidUntil() {
        return validUntil;
    }

    Instant getCreatedAt() {
        return createdAt;
    }
}
