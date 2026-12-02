package com.example.api.usecase.order.impl;

import com.example.api.coupon.application.CouponService;
import com.example.api.order.application.OrderService;
import com.example.api.order.domain.Order;
import com.example.api.order.domain.OrderLine;
import com.example.api.product.application.ProductService;
import com.example.api.usecase.order.CancelOrderUseCase;
import com.example.api.usecase.order.dto.OrderAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CancelOrderUseCaseImpl implements CancelOrderUseCase {

    private final OrderService orderService;
    private final ProductService productService;
    private final CouponService couponService;

    public CancelOrderUseCaseImpl(OrderService orderService,
                                  ProductService productService,
                                  CouponService couponService) {
        this.orderService = orderService;
        this.productService = productService;
        this.couponService = couponService;
    }

    @Override
    @Transactional
    public OrderAppResponse cancel(Long orderId) {
        Order order = orderService.cancel(orderId);
        for (OrderLine line : order.getLines()) {
            productService.increaseStock(line.productId(), line.quantity());
        }
        if (order.getIssuedCouponId() != null) {
            couponService.restore(order.getIssuedCouponId());
        }
        return OrderAppResponse.from(order);
    }
}
