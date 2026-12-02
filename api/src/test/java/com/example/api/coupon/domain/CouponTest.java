package com.example.api.coupon.domain;

import com.example.api.common.exception.InvalidInputException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CouponTest {

    private static final Instant FROM = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant UNTIL = Instant.parse("2026-02-01T00:00:00Z");
    private static final Instant IN_PERIOD = Instant.parse("2026-01-15T00:00:00Z");

    private static Coupon fixed(long value, long minOrder, int quantity) {
        return Coupon.create("정액", DiscountType.FIXED, value, null, minOrder, quantity, FROM, UNTIL, FROM);
    }

    private static Coupon rate(long percent, Long max) {
        return Coupon.create("정률", DiscountType.RATE, percent, max, 0, 10, FROM, UNTIL, FROM);
    }

    @Test
    @DisplayName("정액 할인은 할인액을 그대로 빼되 주문 금액을 넘지 않는다")
    void fixedDiscount() {
        assertThat(fixed(3000, 0, 1).calculateDiscount(10000, IN_PERIOD)).isEqualTo(3000);
        assertThat(fixed(3000, 0, 1).calculateDiscount(2000, IN_PERIOD)).isEqualTo(2000);
    }

    @Test
    @DisplayName("정률 할인은 최대 할인액으로 상한이 걸린다")
    void rateDiscount() {
        assertThat(rate(10, null).calculateDiscount(55555, IN_PERIOD)).isEqualTo(5555);
        assertThat(rate(10, 3000L).calculateDiscount(100000, IN_PERIOD)).isEqualTo(3000);
    }

    @Test
    @DisplayName("최소 주문 금액 미달이면 쓸 수 없다")
    void minOrderAmount() {
        assertThatThrownBy(() -> fixed(1000, 10000, 1).calculateDiscount(9999, IN_PERIOD))
                .isInstanceOf(CouponUnavailableException.class);
    }

    @Test
    @DisplayName("기간 밖에서는 발급도 할인도 안 된다 (validUntil 은 포함하지 않는다)")
    void outOfPeriod() {
        Coupon coupon = fixed(1000, 0, 10);
        assertThatThrownBy(() -> coupon.issue(FROM.minusSeconds(1))).isInstanceOf(CouponUnavailableException.class);
        assertThatThrownBy(() -> coupon.issue(UNTIL)).isInstanceOf(CouponUnavailableException.class);
        assertThatThrownBy(() -> coupon.calculateDiscount(10000, UNTIL)).isInstanceOf(CouponUnavailableException.class);
    }

    @Test
    @DisplayName("총 수량을 넘겨 발급할 수 없다")
    void exhausted() {
        Coupon coupon = fixed(1000, 0, 1);
        coupon.issue(IN_PERIOD);

        assertThat(coupon.getIssuedQuantity()).isEqualTo(1);
        assertThatThrownBy(() -> coupon.issue(IN_PERIOD)).isInstanceOf(CouponUnavailableException.class);
    }

    @Test
    @DisplayName("정률은 100% 이하, 기간은 from < until")
    void invariants() {
        assertThatThrownBy(() -> rate(101, null)).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> Coupon.create("x", DiscountType.FIXED, 1, null, 0, 1, UNTIL, FROM, FROM))
                .isInstanceOf(InvalidInputException.class);
    }
}
