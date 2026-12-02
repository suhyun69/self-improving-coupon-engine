package com.example.api.order.domain;

import com.example.api.common.exception.InvalidInputException;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 주문 도메인 모델. 회원·상품·쿠폰은 식별자로만 참조한다.
 *
 * <p>쿠폰 규칙은 모른다. 할인액은 유스케이스가 쿠폰 도메인에서 계산해 숫자로 넘겨준다.
 *
 * <pre>
 * PENDING_PAYMENT ──markPaid()──► PAID
 *        │
 *        └──────cancel()───────► CANCELLED
 * </pre>
 */
public class Order {

    private final Long id;
    private final Long memberId;
    private final List<OrderLine> lines;
    private final long totalAmount;
    private final long discountAmount;
    private final Long issuedCouponId;
    private OrderStatus status;
    private final Instant orderedAt;
    private Instant paidAt;
    private Instant cancelledAt;

    private Order(Long id, Long memberId, List<OrderLine> lines, long discountAmount, Long issuedCouponId,
                  OrderStatus status, Instant orderedAt, Instant paidAt, Instant cancelledAt) {
        if (memberId == null) {
            throw new InvalidInputException("memberId는 필수입니다.");
        }
        this.id = id;
        this.memberId = memberId;
        this.lines = requireValidLines(lines);
        this.totalAmount = totalOf(this.lines);
        if (discountAmount < 0 || discountAmount > totalAmount) {
            throw new InvalidInputException("discountAmount는 0 이상, 주문 금액 이하여야 합니다.");
        }
        if (issuedCouponId == null && discountAmount > 0) {
            throw new InvalidInputException("쿠폰 없이 할인할 수 없습니다.");
        }
        this.discountAmount = discountAmount;
        this.issuedCouponId = issuedCouponId;
        this.status = Objects.requireNonNull(status, "status는 필수입니다.");
        this.orderedAt = Objects.requireNonNull(orderedAt, "orderedAt은 필수입니다.");
        this.paidAt = paidAt;
        this.cancelledAt = cancelledAt;
    }

    /** 새 주문. 결제 대기 상태로 시작한다. */
    public static Order place(Long memberId, List<OrderLine> lines, Long issuedCouponId, long discountAmount,
                              Instant now) {
        return new Order(null, memberId, lines, discountAmount, issuedCouponId,
                OrderStatus.PENDING_PAYMENT, now, null, null);
    }

    public static Order reconstitute(Long id, Long memberId, List<OrderLine> lines, long discountAmount,
                                     Long issuedCouponId, OrderStatus status,
                                     Instant orderedAt, Instant paidAt, Instant cancelledAt) {
        Objects.requireNonNull(id, "id는 필수입니다.");
        return new Order(id, memberId, lines, discountAmount, issuedCouponId, status,
                orderedAt, paidAt, cancelledAt);
    }

    /** 할인 전 금액. 쿠폰 할인액을 계산하려고 주문 생성 전에 쓴다. */
    public static long totalOf(List<OrderLine> lines) {
        return lines.stream().mapToLong(OrderLine::amount).reduce(0L, Math::addExact);
    }

    public void requirePayable() {
        if (status != OrderStatus.PENDING_PAYMENT) {
            throw new InvalidOrderStatusException(id, status, "결제");
        }
    }

    public void markPaid(Instant now) {
        requirePayable();
        this.status = OrderStatus.PAID;
        this.paidAt = now;
    }

    public void cancel(Instant now) {
        if (status != OrderStatus.PENDING_PAYMENT) {
            throw new InvalidOrderStatusException(id, status, "취소");
        }
        this.status = OrderStatus.CANCELLED;
        this.cancelledAt = now;
    }

    public long getPaymentAmount() {
        return totalAmount - discountAmount;
    }

    public boolean isNew() {
        return id == null;
    }

    private static List<OrderLine> requireValidLines(List<OrderLine> lines) {
        if (lines == null || lines.isEmpty()) {
            throw new InvalidInputException("주문 상품이 하나 이상 있어야 합니다.");
        }
        Set<Long> productIds = new HashSet<>();
        for (OrderLine line : lines) {
            if (!productIds.add(line.productId())) {
                throw new InvalidInputException("같은 상품이 중복되었습니다. productId=" + line.productId());
            }
        }
        return List.copyOf(lines);
    }

    public Long getId() {
        return id;
    }

    public Long getMemberId() {
        return memberId;
    }

    public List<OrderLine> getLines() {
        return lines;
    }

    public long getTotalAmount() {
        return totalAmount;
    }

    public long getDiscountAmount() {
        return discountAmount;
    }

    public Long getIssuedCouponId() {
        return issuedCouponId;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public Instant getOrderedAt() {
        return orderedAt;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }
}
