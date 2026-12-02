package com.example.api.coupon.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IssuedCouponTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final Long MEMBER = 1L;
    private static final Long OTHER = 2L;

    private static IssuedCoupon issued() {
        return IssuedCoupon.reconstitute(10L, 100L, MEMBER, IssuedCouponStatus.ISSUED, null, NOW, null);
    }

    @Test
    @DisplayName("사용하면 USED 가 되고 주문 id 가 남는다")
    void use() {
        IssuedCoupon coupon = issued();
        coupon.use(MEMBER, 7L, NOW);

        assertThat(coupon.getStatus()).isEqualTo(IssuedCouponStatus.USED);
        assertThat(coupon.getUsedOrderId()).isEqualTo(7L);
    }

    @Test
    @DisplayName("한 번 쓴 쿠폰은 다시 쓸 수 없다")
    void useTwice() {
        IssuedCoupon coupon = issued();
        coupon.use(MEMBER, 7L, NOW);

        assertThatThrownBy(() -> coupon.use(MEMBER, 8L, NOW)).isInstanceOf(CouponUnavailableException.class);
    }

    @Test
    @DisplayName("남의 쿠폰은 쓸 수 없다")
    void notOwner() {
        assertThatThrownBy(() -> issued().use(OTHER, 7L, NOW)).isInstanceOf(CouponUnavailableException.class);
    }

    @Test
    @DisplayName("복구하면 다시 ISSUED, 미사용 쿠폰은 복구할 수 없다")
    void restore() {
        IssuedCoupon coupon = issued();
        assertThatThrownBy(coupon::restore).isInstanceOf(CouponUnavailableException.class);

        coupon.use(MEMBER, 7L, NOW);
        coupon.restore();
        assertThat(coupon.getStatus()).isEqualTo(IssuedCouponStatus.ISSUED);
        assertThat(coupon.getUsedOrderId()).isNull();
    }
}
