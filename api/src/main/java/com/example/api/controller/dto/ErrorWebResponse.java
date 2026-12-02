package com.example.api.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 에러 응답 스키마(문서용). 실제 직렬화는 {@code common.web.ErrorResponse} 가 한다.
 * 컨트롤러가 웹 공통 계층 타입을 직접 참조하지 않도록 문서용 타입을 따로 둔다.
 */
@Schema(name = "ErrorResponse", description = "에러 응답")
public record ErrorWebResponse(
        @Schema(example = "2026-12-02T05:51:09.986249Z") String timestamp,
        @Schema(example = "409") int status,
        @Schema(example = "Conflict") String error,
        @Schema(example = "재고가 부족합니다. productId=1, stock=0, requested=1") String message,
        @Schema(description = "검증 실패 시에만 포함") Object fieldErrors,
        @Schema(description = "transaction id(traceId). 응답 헤더 X-Transaction-Id 와 같다",
                example = "6750f1d3c2a84b1e9f0a7c3d5e2b1a90") String traceId
) {
}
