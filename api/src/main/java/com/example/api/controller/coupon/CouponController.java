package com.example.api.controller.coupon;

import com.example.api.controller.coupon.dto.CouponWebResponse;
import com.example.api.controller.coupon.dto.CreateCouponWebRequest;
import com.example.api.controller.coupon.dto.IssueCouponWebRequest;
import com.example.api.controller.coupon.dto.IssuedCouponWebResponse;
import com.example.api.controller.dto.ErrorWebResponse;
import com.example.api.usecase.coupon.CreateCouponUseCase;
import com.example.api.usecase.coupon.IssueCouponUseCase;
import com.example.api.usecase.coupon.ReadCouponUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

@Tag(name = "3. Coupon", description = "쿠폰 발행과 지급")
@RestController
@RequestMapping("/api/coupons")
public class CouponController {

    private final CreateCouponUseCase createCouponUseCase;
    private final IssueCouponUseCase issueCouponUseCase;
    private final ReadCouponUseCase readCouponUseCase;

    public CouponController(CreateCouponUseCase createCouponUseCase,
                            IssueCouponUseCase issueCouponUseCase,
                            ReadCouponUseCase readCouponUseCase) {
        this.createCouponUseCase = createCouponUseCase;
        this.issueCouponUseCase = issueCouponUseCase;
        this.readCouponUseCase = readCouponUseCase;
    }

    @Operation(summary = "쿠폰 발행", description = "할인 방식·수량·기간을 정한 쿠폰 정책을 만든다.")
    @ApiResponse(responseCode = "201", description = "발행됨")
    @ApiResponse(responseCode = "400", description = "검증 실패",
            content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    @PostMapping
    public ResponseEntity<CouponWebResponse> create(@Valid @RequestBody CreateCouponWebRequest request,
                                                    UriComponentsBuilder uriBuilder) {
        CouponWebResponse created = CouponWebResponse.from(createCouponUseCase.create(request.toAppRequest()));
        return ResponseEntity.created(uriBuilder.path("/api/coupons/{id}").buildAndExpand(created.id()).toUri())
                .body(created);
    }

    @Operation(summary = "쿠폰 조회")
    @ApiResponse(responseCode = "404", description = "쿠폰 없음",
            content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    @GetMapping("/{id}")
    public CouponWebResponse get(@PathVariable Long id) {
        return CouponWebResponse.from(readCouponUseCase.readById(id));
    }

    @Operation(summary = "쿠폰 지급", description = "회원에게 한 장 지급한다. 같은 쿠폰은 회원당 한 장.")
    @ApiResponse(responseCode = "201", description = "지급됨")
    @ApiResponse(responseCode = "404", description = "쿠폰 또는 회원 없음",
            content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    @ApiResponse(responseCode = "409", description = "수량 소진, 기간 외, 중복 지급",
            content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    @PostMapping("/{couponId}/issues")
    public ResponseEntity<IssuedCouponWebResponse> issue(@PathVariable Long couponId,
                                                         @Valid @RequestBody IssueCouponWebRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(IssuedCouponWebResponse.from(issueCouponUseCase.issue(request.toAppRequest(couponId))));
    }
}
