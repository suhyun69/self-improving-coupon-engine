package com.example.api.coupon.application;

import com.example.api.coupon.application.port.out.CouponRepositoryPort;
import com.example.api.coupon.application.port.out.IssuedCouponRepositoryPort;
import com.example.api.coupon.domain.Coupon;
import com.example.api.coupon.domain.CouponUnavailableException;
import com.example.api.coupon.domain.DiscountType;
import com.example.api.coupon.domain.IssuedCoupon;
import com.example.api.coupon.domain.IssuedCouponStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 포트를 인메모리 가짜로 바꿔 스프링/DB 없이 발급·사용 흐름을 본다. */
class CouponServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-15T00:00:00Z");

    private FakeCouponRepository coupons;
    private FakeIssuedCouponRepository issuedCoupons;
    private CouponService service;

    @BeforeEach
    void setUp() {
        coupons = new FakeCouponRepository();
        issuedCoupons = new FakeIssuedCouponRepository();
        service = new CouponService(coupons, issuedCoupons, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private Coupon createCoupon(int quantity) {
        return service.create("10% 할인", DiscountType.RATE, 10, 5000L, 10000, quantity,
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z"));
    }

    @Test
    @DisplayName("지급하면 발급 수량이 오르고 ISSUED 쿠폰이 생긴다")
    void issue() {
        Coupon coupon = createCoupon(10);

        IssuedCoupon issued = service.issue(coupon.getId(), 1L);

        assertThat(issued.getStatus()).isEqualTo(IssuedCouponStatus.ISSUED);
        assertThat(service.getById(coupon.getId()).getIssuedQuantity()).isEqualTo(1);
        assertThat(service.getIssuedCoupons(1L)).hasSize(1);
    }

    @Test
    @DisplayName("같은 회원에게 같은 쿠폰을 두 번 줄 수 없다")
    void issueTwice() {
        Coupon coupon = createCoupon(10);
        service.issue(coupon.getId(), 1L);

        assertThatThrownBy(() -> service.issue(coupon.getId(), 1L)).isInstanceOf(CouponUnavailableException.class);
        assertThat(service.getById(coupon.getId()).getIssuedQuantity()).isEqualTo(1);
    }

    @Test
    @DisplayName("수량이 소진되면 더 지급할 수 없다")
    void exhausted() {
        Coupon coupon = createCoupon(1);
        service.issue(coupon.getId(), 1L);

        assertThatThrownBy(() -> service.issue(coupon.getId(), 2L)).isInstanceOf(CouponUnavailableException.class);
    }

    @Test
    @DisplayName("할인 계산 → 사용 → 복구")
    void calculateUseRestore() {
        Coupon coupon = createCoupon(10);
        IssuedCoupon issued = service.issue(coupon.getId(), 1L);

        assertThat(service.calculateDiscount(issued.getId(), 1L, 30000)).isEqualTo(3000);
        assertThat(service.calculateDiscount(issued.getId(), 1L, 100000)).isEqualTo(5000);

        service.use(issued.getId(), 1L, 77L);
        assertThatThrownBy(() -> service.calculateDiscount(issued.getId(), 1L, 30000))
                .isInstanceOf(CouponUnavailableException.class);

        service.restore(issued.getId());
        assertThat(service.getIssuedCoupon(issued.getId()).getStatus()).isEqualTo(IssuedCouponStatus.ISSUED);
    }

    private static final class FakeCouponRepository implements CouponRepositoryPort {
        private final Map<Long, Coupon> store = new HashMap<>();
        private final AtomicLong sequence = new AtomicLong();

        @Override
        public Coupon save(Coupon c) {
            Long id = c.isNew() ? sequence.incrementAndGet() : c.getId();
            Coupon saved = Coupon.reconstitute(id, c.getName(), c.getDiscountType(), c.getDiscountValue(),
                    c.getMaxDiscountAmount(), c.getMinOrderAmount(), c.getTotalQuantity(), c.getIssuedQuantity(),
                    c.getValidFrom(), c.getValidUntil(), c.getCreatedAt());
            store.put(id, saved);
            return saved;
        }

        @Override
        public Optional<Coupon> findById(Long id) {
            return Optional.ofNullable(store.get(id));
        }
    }

    private static final class FakeIssuedCouponRepository implements IssuedCouponRepositoryPort {
        private final Map<Long, IssuedCoupon> store = new HashMap<>();
        private final AtomicLong sequence = new AtomicLong();

        @Override
        public IssuedCoupon save(IssuedCoupon c) {
            Long id = c.isNew() ? sequence.incrementAndGet() : c.getId();
            IssuedCoupon saved = IssuedCoupon.reconstitute(id, c.getCouponId(), c.getMemberId(), c.getStatus(),
                    c.getUsedOrderId(), c.getIssuedAt(), c.getUsedAt());
            store.put(id, saved);
            return saved;
        }

        @Override
        public Optional<IssuedCoupon> findById(Long id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public boolean existsByCouponIdAndMemberId(Long couponId, Long memberId) {
            return store.values().stream()
                    .anyMatch(c -> c.getCouponId().equals(couponId) && c.getMemberId().equals(memberId));
        }

        @Override
        public List<IssuedCoupon> findByMemberId(Long memberId) {
            return store.values().stream()
                    .filter(c -> c.getMemberId().equals(memberId))
                    .sorted(Comparator.comparing(IssuedCoupon::getId))
                    .toList();
        }
    }
}
