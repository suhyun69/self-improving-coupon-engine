package com.example.api.controller.member;

import com.example.api.controller.coupon.dto.IssuedCouponWebResponse;
import com.example.api.controller.dto.ErrorWebResponse;
import com.example.api.controller.member.dto.MemberWebResponse;
import com.example.api.controller.member.dto.SignUpWebRequest;
import com.example.api.usecase.coupon.ReadCouponUseCase;
import com.example.api.usecase.member.ReadMemberUseCase;
import com.example.api.usecase.member.SignUpUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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

import java.util.List;

@Tag(name = "1. Member", description = "회원")
@RestController
@RequestMapping("/api/members")
public class MemberController {

    private final SignUpUseCase signUpUseCase;
    private final ReadMemberUseCase readMemberUseCase;
    private final ReadCouponUseCase readCouponUseCase;

    public MemberController(SignUpUseCase signUpUseCase,
                            ReadMemberUseCase readMemberUseCase,
                            ReadCouponUseCase readCouponUseCase) {
        this.signUpUseCase = signUpUseCase;
        this.readMemberUseCase = readMemberUseCase;
        this.readCouponUseCase = readCouponUseCase;
    }

    @Operation(summary = "회원가입")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "가입됨"),
            @ApiResponse(responseCode = "400", description = "검증 실패",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class))),
            @ApiResponse(responseCode = "409", description = "이미 가입된 email",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @PostMapping
    public ResponseEntity<MemberWebResponse> signUp(@Valid @RequestBody SignUpWebRequest request,
                                                    UriComponentsBuilder uriBuilder) {
        MemberWebResponse created = MemberWebResponse.from(signUpUseCase.signUp(request.toAppRequest()));
        return ResponseEntity.created(uriBuilder.path("/api/members/{id}").buildAndExpand(created.id()).toUri())
                .body(created);
    }

    @Operation(summary = "회원 조회")
    @ApiResponse(responseCode = "404", description = "회원 없음",
            content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    @GetMapping("/{id}")
    public MemberWebResponse get(@PathVariable Long id) {
        return MemberWebResponse.from(readMemberUseCase.readById(id));
    }

    @Operation(summary = "회원이 지급받은 쿠폰 목록")
    @ApiResponse(responseCode = "404", description = "회원 없음",
            content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    @GetMapping("/{memberId}/coupons")
    public List<IssuedCouponWebResponse> coupons(@PathVariable Long memberId) {
        return readCouponUseCase.readIssuedCoupons(memberId).stream()
                .map(IssuedCouponWebResponse::from)
                .toList();
    }
}
