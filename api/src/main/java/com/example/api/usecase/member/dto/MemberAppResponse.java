package com.example.api.usecase.member.dto;

import com.example.api.member.domain.Member;

import java.time.Instant;

/** 비밀번호는 내보내지 않는다. */
public record MemberAppResponse(Long id, String email, String name, Instant createdAt) {

    public static MemberAppResponse from(Member member) {
        return new MemberAppResponse(member.getId(), member.getEmail(), member.getName(), member.getCreatedAt());
    }
}
