package com.example.api.member.application.port.out;

/**
 * 비밀번호 단방향 인코딩. 구현(BCrypt 등)은 어댑터가 정한다.
 */
public interface PasswordEncoderPort {

    String encode(String rawPassword);

    boolean matches(String rawPassword, String encodedPassword);
}
