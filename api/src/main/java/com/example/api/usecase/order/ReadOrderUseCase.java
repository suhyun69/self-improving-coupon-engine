package com.example.api.usecase.order;

import com.example.api.usecase.order.dto.OrderAppResponse;

public interface ReadOrderUseCase {

    OrderAppResponse readById(Long orderId);
}
