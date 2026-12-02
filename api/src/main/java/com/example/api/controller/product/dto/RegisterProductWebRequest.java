package com.example.api.controller.product.dto;

import com.example.api.usecase.product.dto.RegisterProductAppRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "상품 등록 요청")
public record RegisterProductWebRequest(
        @Schema(example = "무선 키보드", maxLength = 100, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "name은 필수입니다.")
        @Size(max = 100, message = "name은 100자를 넘을 수 없습니다.")
        String name,

        @Schema(description = "판매가(원)", example = "50000", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "price는 필수입니다.")
        @Min(value = 1, message = "price는 1 이상이어야 합니다.")
        Long price,

        @Schema(description = "재고 수량", example = "100", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "stock은 필수입니다.")
        @Min(value = 0, message = "stock은 0 이상이어야 합니다.")
        Integer stock
) {
    public RegisterProductAppRequest toAppRequest() {
        return new RegisterProductAppRequest(name, price, stock);
    }
}
