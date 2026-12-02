package com.example.api.controller.member.dto;

import com.example.api.usecase.member.dto.SignUpAppRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "회원가입 요청")
public record SignUpWebRequest(
        @Schema(example = "buyer@example.com", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "email은 필수입니다.")
        @Email(message = "email 형식이 올바르지 않습니다.")
        @Size(max = 100, message = "email은 100자를 넘을 수 없습니다.")
        String email,

        @Schema(example = "password123", minLength = 8, maxLength = 64, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "password는 필수입니다.")
        @Size(min = 8, max = 64, message = "password는 8~64자여야 합니다.")
        String password,

        @Schema(example = "홍길동", maxLength = 50, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "name은 필수입니다.")
        @Size(max = 50, message = "name은 50자를 넘을 수 없습니다.")
        String name
) {
    public SignUpAppRequest toAppRequest() {
        return new SignUpAppRequest(email, password, name);
    }

    @Override
    public String toString() {
        return "SignUpWebRequest[email=" + email + ", password=****, name=" + name + "]";
    }
}
