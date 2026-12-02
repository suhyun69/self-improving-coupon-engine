package com.example.api.order.adapter.out.persistence;

import com.example.api.order.domain.OrderStatus;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** {@code order} 는 SQL 예약어라 테이블 이름을 {@code orders} 로 쓴다. */
@Entity
@Table(name = "orders")
public class OrderJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long memberId;

    /** 주문 상품은 주문과 생명주기가 같아 값 타입 컬렉션으로 둔다. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "order_line", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "line_no")
    private List<OrderLineEmbeddable> lines = new ArrayList<>();

    @Column(nullable = false)
    private long totalAmount;

    @Column(nullable = false)
    private long discountAmount;

    private Long issuedCouponId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status;

    /** 결제 승인과 취소가 동시에 들어오는 경우를 막는다. */
    @Version
    private long version;

    @Column(nullable = false, updatable = false)
    private Instant orderedAt;

    private Instant paidAt;

    private Instant cancelledAt;

    protected OrderJpaEntity() {
    }

    OrderJpaEntity(Long memberId, List<OrderLineEmbeddable> lines, long totalAmount, long discountAmount,
                   Long issuedCouponId, OrderStatus status, Instant orderedAt) {
        this.memberId = memberId;
        this.lines = new ArrayList<>(lines);
        this.totalAmount = totalAmount;
        this.discountAmount = discountAmount;
        this.issuedCouponId = issuedCouponId;
        this.status = status;
        this.orderedAt = orderedAt;
    }

    void applyStatus(OrderStatus status, Instant paidAt, Instant cancelledAt) {
        this.status = status;
        this.paidAt = paidAt;
        this.cancelledAt = cancelledAt;
    }

    Long getId() {
        return id;
    }

    Long getMemberId() {
        return memberId;
    }

    List<OrderLineEmbeddable> getLines() {
        return lines;
    }

    long getDiscountAmount() {
        return discountAmount;
    }

    Long getIssuedCouponId() {
        return issuedCouponId;
    }

    OrderStatus getStatus() {
        return status;
    }

    Instant getOrderedAt() {
        return orderedAt;
    }

    Instant getPaidAt() {
        return paidAt;
    }

    Instant getCancelledAt() {
        return cancelledAt;
    }
}
