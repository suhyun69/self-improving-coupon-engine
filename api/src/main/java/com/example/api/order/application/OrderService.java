package com.example.api.order.application;

import com.example.api.order.application.port.out.OrderRepositoryPort;
import com.example.api.order.domain.Order;
import com.example.api.order.domain.OrderLine;
import com.example.api.order.domain.OrderNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class OrderService {

    private final OrderRepositoryPort repository;
    private final Clock clock;

    public OrderService(OrderRepositoryPort repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public Order place(Long memberId, List<OrderLine> lines, Long issuedCouponId, long discountAmount) {
        return repository.save(Order.place(memberId, lines, issuedCouponId, discountAmount, Instant.now(clock)));
    }

    public Order getById(Long orderId) {
        return repository.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    /** 결제 가능한(PENDING_PAYMENT) 주문을 돌려준다. */
    public Order getPayable(Long orderId) {
        Order order = getById(orderId);
        order.requirePayable();
        return order;
    }

    public Order markPaid(Long orderId) {
        Order order = getById(orderId);
        order.markPaid(Instant.now(clock));
        return repository.save(order);
    }

    public Order cancel(Long orderId) {
        Order order = getById(orderId);
        order.cancel(Instant.now(clock));
        return repository.save(order);
    }
}
