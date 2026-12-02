package com.example.api.controller.payment;

import com.example.api.controller.dto.ErrorWebResponse;
import com.example.api.controller.payment.dto.PayOrderWebRequest;
import com.example.api.controller.payment.dto.PaymentWebResponse;
import com.example.api.usecase.payment.PayOrderUseCase;
import com.example.api.usecase.payment.ReadPaymentUseCase;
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

@Tag(name = "5. Payment", description = "결제")
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PayOrderUseCase payOrderUseCase;
    private final ReadPaymentUseCase readPaymentUseCase;

    public PaymentController(PayOrderUseCase payOrderUseCase, ReadPaymentUseCase readPaymentUseCase) {
        this.payOrderUseCase = payOrderUseCase;
        this.readPaymentUseCase = readPaymentUseCase;
    }

    @Operation(summary = "결제",
            description = "PG 승인을 요청한다. 거절돼도 201 + status=FAILED 로 결제 기록을 돌려주고, 주문은 결제 대기로 남는다.")
    @ApiResponse(responseCode = "201", description = "결제 기록 생성(승인 또는 거절)")
    @ApiResponse(responseCode = "404", description = "주문 없음",
            content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    @ApiResponse(responseCode = "409", description = "결제할 수 없는 주문 상태",
            content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    @PostMapping
    public ResponseEntity<PaymentWebResponse> pay(@Valid @RequestBody PayOrderWebRequest request,
                                                  UriComponentsBuilder uriBuilder) {
        PaymentWebResponse created = PaymentWebResponse.from(payOrderUseCase.pay(request.toAppRequest()));
        return ResponseEntity.created(uriBuilder.path("/api/payments/{id}").buildAndExpand(created.id()).toUri())
                .body(created);
    }

    @Operation(summary = "결제 조회")
    @ApiResponse(responseCode = "404", description = "결제 없음",
            content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    @GetMapping("/{id}")
    public PaymentWebResponse get(@PathVariable Long id) {
        return PaymentWebResponse.from(readPaymentUseCase.readById(id));
    }
}
