package com.example.api.order.application.port.out;

import com.example.api.order.domain.Order;

import java.util.Optional;

public interface OrderRepositoryPort {

    Order save(Order order);

    Optional<Order> findById(Long id);
}
