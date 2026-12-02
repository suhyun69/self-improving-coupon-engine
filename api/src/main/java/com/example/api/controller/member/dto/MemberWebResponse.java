package com.example.api.controller.member.dto;

import com.example.api.usecase.member.dto.MemberAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "회원")
public record MemberWebResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "buyer@example.com") String email,
        @Schema(example = "홍길동") String name,
        Instant createdAt
) {
    public static MemberWebResponse from(MemberAppResponse r) {
        return new MemberWebResponse(r.id(), r.email(), r.name(), r.createdAt());
    }
}
