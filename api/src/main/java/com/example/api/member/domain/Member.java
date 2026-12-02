package com.example.api.member.domain;

import com.example.api.common.exception.InvalidInputException;

import java.time.Instant;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 회원 도메인 모델. 프레임워크 의존이 없다.
 *
 * <p>비밀번호는 이미 인코딩된 값만 보관한다. 원문 비밀번호 규칙은
 * {@link #requireValidRawPassword(String)} 로 인코딩 전에 검사한다.
 */
public class Member {

    public static final int MAX_EMAIL_LENGTH = 100;
    public static final int MAX_NAME_LENGTH = 50;
    public static final int MIN_PASSWORD_LENGTH = 8;
    public static final int MAX_PASSWORD_LENGTH = 64;

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final Long id;
    private final String email;
    private final String encodedPassword;
    private final String name;
    private final Instant createdAt;

    private Member(Long id, String email, String encodedPassword, String name, Instant createdAt) {
        this.id = id;
        this.email = requireValidEmail(email);
        this.encodedPassword = requireText(encodedPassword, "encodedPassword");
        this.name = requireValidName(name);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt은 필수입니다.");
    }

    public static Member create(String email, String encodedPassword, String name, Instant now) {
        return new Member(null, email, encodedPassword, name, now);
    }

    public static Member reconstitute(Long id, String email, String encodedPassword, String name, Instant createdAt) {
        Objects.requireNonNull(id, "id는 필수입니다.");
        return new Member(id, email, encodedPassword, name, createdAt);
    }

    /** 인코딩 전 원문 비밀번호 규칙. */
    public static void requireValidRawPassword(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new InvalidInputException("password는 필수입니다.");
        }
        if (rawPassword.length() < MIN_PASSWORD_LENGTH || rawPassword.length() > MAX_PASSWORD_LENGTH) {
            throw new InvalidInputException(
                    "password는 " + MIN_PASSWORD_LENGTH + "~" + MAX_PASSWORD_LENGTH + "자여야 합니다.");
        }
    }

    public boolean isNew() {
        return id == null;
    }

    private static String requireValidEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new InvalidInputException("email은 필수입니다.");
        }
        if (email.length() > MAX_EMAIL_LENGTH || !EMAIL.matcher(email).matches()) {
            throw new InvalidInputException("email 형식이 올바르지 않습니다.");
        }
        return email;
    }

    private static String requireValidName(String name) {
        if (name == null || name.isBlank()) {
            throw new InvalidInputException("name은 필수입니다.");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new InvalidInputException("name은 " + MAX_NAME_LENGTH + "자를 넘을 수 없습니다.");
        }
        return name;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new InvalidInputException(field + "은 필수입니다.");
        }
        return value;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getEncodedPassword() {
        return encodedPassword;
    }

    public String getName() {
        return name;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
