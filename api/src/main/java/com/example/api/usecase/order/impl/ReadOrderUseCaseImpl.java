package com.example.api.usecase.order.impl;

import com.example.api.order.application.OrderService;
import com.example.api.usecase.order.ReadOrderUseCase;
import com.example.api.usecase.order.dto.OrderAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReadOrderUseCaseImpl implements ReadOrderUseCase {

    private final OrderService orderService;

    public ReadOrderUseCaseImpl(OrderService orderService) {
        this.orderService = orderService;
    }

    @Override
    @Transactional(readOnly = true)
    public OrderAppResponse readById(Long orderId) {
        return OrderAppResponse.from(orderService.getById(orderId));
    }
}
