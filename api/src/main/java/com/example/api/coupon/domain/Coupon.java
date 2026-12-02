package com.example.api.coupon.domain;

import com.example.api.common.exception.InvalidInputException;

import java.time.Instant;
import java.util.Objects;

/**
 * 쿠폰 정책(발행된 쿠폰). 회원에게 지급된 개별 쿠폰은 {@link IssuedCoupon} 이다.
 *
 * <p>총 발급 수량과 유효 기간을 스스로 지키고, 주문 금액에 대한 할인액을 계산한다.
 */
public class Coupon {

    public static final int MAX_NAME_LENGTH = 100;

    private final Long id;
    private final String name;
    private final DiscountType discountType;
    private final long discountValue;
    private final Long maxDiscountAmount;
    private final long minOrderAmount;
    private final int totalQuantity;
    private int issuedQuantity;
    private final Instant validFrom;
    private final Instant validUntil;
    private final Instant createdAt;

    private Coupon(Long id, String name, DiscountType discountType, long discountValue, Long maxDiscountAmount,
                   long minOrderAmount, int totalQuantity, int issuedQuantity,
                   Instant validFrom, Instant validUntil, Instant createdAt) {
        this.id = id;
        this.name = requireValidName(name);
        this.discountType = Objects.requireNonNull(discountType, "discountType은 필수입니다.");
        this.discountValue = requireValidDiscountValue(discountType, discountValue);
        this.maxDiscountAmount = requireValidMaxDiscount(maxDiscountAmount);
        if (minOrderAmount < 0) {
            throw new InvalidInputException("minOrderAmount는 0 이상이어야 합니다.");
        }
        this.minOrderAmount = minOrderAmount;
        if (totalQuantity < 1) {
            throw new InvalidInputException("totalQuantity는 1 이상이어야 합니다.");
        }
        if (issuedQuantity < 0 || issuedQuantity > totalQuantity) {
            throw new InvalidInputException("issuedQuantity가 범위를 벗어났습니다.");
        }
        this.totalQuantity = totalQuantity;
        this.issuedQuantity = issuedQuantity;
        if (validFrom == null || validUntil == null) {
            throw new InvalidInputException("validFrom, validUntil은 필수입니다.");
        }
        if (!validFrom.isBefore(validUntil)) {
            throw new InvalidInputException("validFrom은 validUntil보다 앞서야 합니다.");
        }
        this.validFrom = validFrom;
        this.validUntil = validUntil;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt은 필수입니다.");
    }

    public static Coupon create(String name, DiscountType discountType, long discountValue, Long maxDiscountAmount,
                                long minOrderAmount, int totalQuantity,
                                Instant validFrom, Instant validUntil, Instant now) {
        return new Coupon(null, name, discountType, discountValue, maxDiscountAmount, minOrderAmount,
                totalQuantity, 0, validFrom, validUntil, now);
    }

    public static Coupon reconstitute(Long id, String name, DiscountType discountType, long discountValue,
                                      Long maxDiscountAmount, long minOrderAmount, int totalQuantity,
                                      int issuedQuantity, Instant validFrom, Instant validUntil, Instant createdAt) {
        Objects.requireNonNull(id, "id는 필수입니다.");
        return new Coupon(id, name, discountType, discountValue, maxDiscountAmount, minOrderAmount,
                totalQuantity, issuedQuantity, validFrom, validUntil, createdAt);
    }

    /** 회원에게 한 장 지급한다. 기간 밖이거나 수량이 소진되면 예외. 발급 수량만 올리고, 개별 쿠폰은 호출자가 만든다. */
    public void issue(Instant now) {
        requireAvailableAt(now);
        if (issuedQuantity >= totalQuantity) {
            throw new CouponUnavailableException("쿠폰 발급 수량이 모두 소진되었습니다. couponId=" + id);
        }
        issuedQuantity++;
    }

    /** 주문 금액에 대한 할인액. 결과는 주문 금액을 넘지 않는다. */
    public long calculateDiscount(long orderAmount, Instant now) {
        requireAvailableAt(now);
        if (orderAmount < minOrderAmount) {
            throw new CouponUnavailableException(
                    "최소 주문 금액(" + minOrderAmount + "원)을 넘지 않아 쿠폰을 쓸 수 없습니다. orderAmount=" + orderAmount);
        }
        long discount = switch (discountType) {
            case FIXED -> discountValue;
            case RATE -> {
                long byRate = orderAmount * discountValue / 100;
                yield maxDiscountAmount == null ? byRate : Math.min(byRate, maxDiscountAmount);
            }
        };
        return Math.min(discount, orderAmount);
    }

    public boolean isNew() {
        return id == null;
    }

    private void requireAvailableAt(Instant now) {
        if (now.isBefore(validFrom) || !now.isBefore(validUntil)) {
            throw new CouponUnavailableException("쿠폰 유효 기간이 아닙니다. couponId=" + id);
        }
    }

    private static String requireValidName(String name) {
        if (name == null || name.isBlank()) {
            throw new InvalidInputException("name은 필수입니다.");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new InvalidInputException("name은 " + MAX_NAME_LENGTH + "자를 넘을 수 없습니다.");
        }
        return name;
    }

    private static long requireValidDiscountValue(DiscountType type, long value) {
        if (value < 1) {
            throw new InvalidInputException("discountValue는 1 이상이어야 합니다.");
        }
        if (type == DiscountType.RATE && value > 100) {
            throw new InvalidInputException("정률 할인의 discountValue는 100 이하여야 합니다.");
        }
        return value;
    }

    private static Long requireValidMaxDiscount(Long maxDiscountAmount) {
        if (maxDiscountAmount != null && maxDiscountAmount < 1) {
            throw new InvalidInputException("maxDiscountAmount는 1 이상이어야 합니다.");
        }
        return maxDiscountAmount;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public DiscountType getDiscountType() {
        return discountType;
    }

    public long getDiscountValue() {
        return discountValue;
    }

    public Long getMaxDiscountAmount() {
        return maxDiscountAmount;
    }

    public long getMinOrderAmount() {
        return minOrderAmount;
    }

    public int getTotalQuantity() {
        return totalQuantity;
    }

    public int getIssuedQuantity() {
        return issuedQuantity;
    }

    public Instant getValidFrom() {
        return validFrom;
    }

    public Instant getValidUntil() {
        return validUntil;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
