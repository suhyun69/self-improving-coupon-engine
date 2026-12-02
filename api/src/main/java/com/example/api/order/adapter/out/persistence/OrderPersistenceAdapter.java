package com.example.api.order.adapter.out.persistence;

import com.example.api.order.application.port.out.OrderRepositoryPort;
import com.example.api.order.domain.Order;
import com.example.api.order.domain.OrderLine;
import com.example.api.order.domain.OrderNotFoundException;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class OrderPersistenceAdapter implements OrderRepositoryPort {

    private final OrderJpaRepository jpaRepository;

    OrderPersistenceAdapter(OrderJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Order save(Order order) {
        OrderJpaEntity entity;
        if (order.isNew()) {
            entity = new OrderJpaEntity(
                    order.getMemberId(),
                    order.getLines().stream()
                            .map(l -> new OrderLineEmbeddable(l.productId(), l.productName(), l.unitPrice(), l.quantity()))
                            .toList(),
                    order.getTotalAmount(),
                    order.getDiscountAmount(),
                    order.getIssuedCouponId(),
                    order.getStatus(),
                    order.getOrderedAt());
        } else {
            // 주문 생성 뒤에 바뀌는 것은 상태뿐이다.
            entity = jpaRepository.findById(order.getId())
                    .orElseThrow(() -> new OrderNotFoundException(order.getId()));
            entity.applyStatus(order.getStatus(), order.getPaidAt(), order.getCancelledAt());
        }
        return toDomain(jpaRepository.save(entity));
    }

    @Override
    public Optional<Order> findById(Long id) {
        return jpaRepository.findById(id).map(OrderPersistenceAdapter::toDomain);
    }

    private static Order toDomain(OrderJpaEntity e) {
        return Order.reconstitute(
                e.getId(),
                e.getMemberId(),
                e.getLines().stream()
                        .map(l -> new OrderLine(l.getProductId(), l.getProductName(), l.getUnitPrice(), l.getQuantity()))
                        .toList(),
                e.getDiscountAmount(),
                e.getIssuedCouponId(),
                e.getStatus(),
                e.getOrderedAt(),
                e.getPaidAt(),
                e.getCancelledAt());
    }
}
