package com.example.api.usecase.order.impl;

import com.example.api.common.exception.InvalidInputException;
import com.example.api.coupon.application.CouponService;
import com.example.api.member.application.MemberService;
import com.example.api.order.application.OrderService;
import com.example.api.order.domain.Order;
import com.example.api.order.domain.OrderLine;
import com.example.api.product.application.ProductService;
import com.example.api.product.domain.Product;
import com.example.api.usecase.order.PlaceOrderUseCase;
import com.example.api.usecase.order.dto.OrderAppResponse;
import com.example.api.usecase.order.dto.PlaceOrderAppRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

/**
 * 네 도메인(member, product, coupon, order)을 조율한다. 어느 단계에서 실패하든 재고 차감과
 * 쿠폰 사용이 함께 롤백된다.
 */
@Service
public class PlaceOrderUseCaseImpl implements PlaceOrderUseCase {

    private final MemberService memberService;
    private final ProductService productService;
    private final CouponService couponService;
    private final OrderService orderService;

    public PlaceOrderUseCaseImpl(MemberService memberService,
                                 ProductService productService,
                                 CouponService couponService,
                                 OrderService orderService) {
        this.memberService = memberService;
        this.productService = productService;
        this.couponService = couponService;
        this.orderService = orderService;
    }

    @Override
    @Transactional
    public OrderAppResponse place(PlaceOrderAppRequest request) {
        if (request.items().isEmpty()) {
            throw new InvalidInputException("주문 상품이 하나 이상 있어야 합니다.");
        }
        memberService.ensureExists(request.memberId());

        // 상품 id 순으로 차감해 여러 주문이 같은 상품들을 잡을 때 순서가 엇갈리지 않게 한다.
        List<OrderLine> lines = request.items().stream()
                .sorted(Comparator.comparing(PlaceOrderAppRequest.OrderItemAppRequest::productId,
                        Comparator.nullsFirst(Comparator.naturalOrder())))
                .map(item -> {
                    Product product = productService.decreaseStock(item.productId(), item.quantity());
                    return new OrderLine(product.getId(), product.getName(), product.getPrice(), item.quantity());
                })
                .toList();

        Long issuedCouponId = request.issuedCouponId();
        long discount = (issuedCouponId == null)
                ? 0L
                : couponService.calculateDiscount(issuedCouponId, request.memberId(), Order.totalOf(lines));

        Order order = orderService.place(request.memberId(), lines, issuedCouponId, discount);

        if (issuedCouponId != null) {
            couponService.use(issuedCouponId, request.memberId(), order.getId());
        }
        return OrderAppResponse.from(order);
    }
}
