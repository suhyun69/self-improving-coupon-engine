package com.example.api.usecase.member.dto;

public record SignUpAppRequest(String email, String password, String name) {

    /** 비밀번호 원문이 로그에 찍히지 않도록 가린다. */
    @Override
    public String toString() {
        return "SignUpAppRequest[email=" + email + ", password=****, name=" + name + "]";
    }
}
