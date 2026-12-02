package com.example.api.controller.order;

import com.example.api.controller.dto.ErrorWebResponse;
import com.example.api.controller.order.dto.OrderWebResponse;
import com.example.api.controller.order.dto.PlaceOrderWebRequest;
import com.example.api.usecase.order.CancelOrderUseCase;
import com.example.api.usecase.order.PlaceOrderUseCase;
import com.example.api.usecase.order.ReadOrderUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

@Tag(name = "4. Order", description = "주문")
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final PlaceOrderUseCase placeOrderUseCase;
    private final CancelOrderUseCase cancelOrderUseCase;
    private final ReadOrderUseCase readOrderUseCase;

    public OrderController(PlaceOrderUseCase placeOrderUseCase,
                           CancelOrderUseCase cancelOrderUseCase,
                           ReadOrderUseCase readOrderUseCase) {
        this.placeOrderUseCase = placeOrderUseCase;
        this.cancelOrderUseCase = cancelOrderUseCase;
        this.readOrderUseCase = readOrderUseCase;
    }

    @Operation(summary = "주문", description = "재고를 차감하고 쿠폰을 사용 처리한다. 주문은 결제 대기 상태로 시작한다.")
    @ApiResponse(responseCode = "201", description = "주문됨")
    @ApiResponse(responseCode = "404", description = "회원/상품/쿠폰 없음",
            content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    @ApiResponse(responseCode = "409", description = "재고 부족, 쿠폰 사용 불가",
            content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    @PostMapping
    public ResponseEntity<OrderWebResponse> place(@Valid @RequestBody PlaceOrderWebRequest request,
                                                  UriComponentsBuilder uriBuilder) {
        OrderWebResponse created = OrderWebResponse.from(placeOrderUseCase.place(request.toAppRequest()));
        return ResponseEntity.created(uriBuilder.path("/api/orders/{id}").buildAndExpand(created.id()).toUri())
                .body(created);
    }

    @Operation(summary = "주문 조회")
    @ApiResponse(responseCode = "404", description = "주문 없음",
            content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    @GetMapping("/{id}")
    public OrderWebResponse get(@PathVariable Long id) {
        return OrderWebResponse.from(readOrderUseCase.readById(id));
    }

    @Operation(summary = "주문 취소", description = "결제 전 주문만 취소할 수 있다. 재고와 쿠폰을 되돌린다.")
    @ApiResponse(responseCode = "409", description = "이미 결제됐거나 취소된 주문",
            content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    @PostMapping("/{id}/cancel")
    public OrderWebResponse cancel(@PathVariable Long id) {
        return OrderWebResponse.from(cancelOrderUseCase.cancel(id));
    }
}
