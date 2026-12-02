package com.example.api.usecase.order;

import com.example.api.coupon.application.CouponService;
import com.example.api.member.application.MemberService;
import com.example.api.order.application.OrderService;
import com.example.api.order.domain.Order;
import com.example.api.order.domain.OrderLine;
import com.example.api.order.domain.OrderStatus;
import com.example.api.product.application.ProductService;
import com.example.api.product.domain.Product;
import com.example.api.product.domain.ProductStatus;
import com.example.api.usecase.order.dto.OrderAppResponse;
import com.example.api.usecase.order.dto.PlaceOrderAppRequest;
import com.example.api.usecase.order.dto.PlaceOrderAppRequest.OrderItemAppRequest;
import com.example.api.usecase.order.impl.PlaceOrderUseCaseImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 유스케이스가 네 도메인 서비스를 올바른 순서와 값으로 부르는지 본다. */
class PlaceOrderUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private MemberService memberService;
    private ProductService productService;
    private CouponService couponService;
    private OrderService orderService;
    private PlaceOrderUseCase useCase;

    @BeforeEach
    void setUp() {
        memberService = mock(MemberService.class);
        productService = mock(ProductService.class);
        couponService = mock(CouponService.class);
        orderService = mock(OrderService.class);
        useCase = new PlaceOrderUseCaseImpl(memberService, productService, couponService, orderService);

        when(productService.decreaseStock(1L, 2)).thenReturn(product(1L, "키보드", 50000));
        when(productService.decreaseStock(2L, 1)).thenReturn(product(2L, "마우스", 20000));
    }

    private static Product product(Long id, String name, long price) {
        return Product.reconstitute(id, name, price, 10, ProductStatus.ON_SALE, NOW, NOW);
    }

    private static Order saved(Long memberId, List<OrderLine> lines, Long couponId, long discount) {
        return Order.reconstitute(100L, memberId, lines, discount, couponId, OrderStatus.PENDING_PAYMENT,
                NOW, null, null);
    }

    @Test
    @DisplayName("쿠폰을 쓰면 할인액을 계산해 주문하고, 생성된 주문 id 로 쿠폰을 사용 처리한다")
    void withCoupon() {
        when(couponService.calculateDiscount(9L, 1L, 120000)).thenReturn(5000L);
        when(orderService.place(eq(1L), any(), eq(9L), eq(5000L)))
                .thenAnswer(inv -> saved(1L, inv.getArgument(1), 9L, 5000L));

        // 상품 id 역순으로 넣어도 id 순으로 차감한다
        OrderAppResponse response = useCase.place(new PlaceOrderAppRequest(1L,
                List.of(new OrderItemAppRequest(2L, 1), new OrderItemAppRequest(1L, 2)), 9L));

        assertThat(response.paymentAmount()).isEqualTo(115000);
        InOrder order = inOrder(memberService, productService, couponService, orderService);
        order.verify(memberService).ensureExists(1L);
        order.verify(productService).decreaseStock(1L, 2);
        order.verify(productService).decreaseStock(2L, 1);
        order.verify(couponService).calculateDiscount(9L, 1L, 120000);
        order.verify(orderService).place(eq(1L), any(), eq(9L), eq(5000L));
        order.verify(couponService).use(9L, 1L, 100L);
    }

    @Test
    @DisplayName("쿠폰 없이 주문하면 쿠폰 서비스를 부르지 않는다")
    void withoutCoupon() {
        when(orderService.place(eq(1L), any(), eq(null), eq(0L)))
                .thenAnswer(inv -> saved(1L, inv.getArgument(1), null, 0L));

        OrderAppResponse response = useCase.place(
                new PlaceOrderAppRequest(1L, List.of(new OrderItemAppRequest(1L, 2)), null));

        assertThat(response.discountAmount()).isZero();
        verify(couponService, never()).calculateDiscount(anyLong(), anyLong(), anyLong());
        verify(couponService, never()).use(anyLong(), anyLong(), anyLong());
    }
}
