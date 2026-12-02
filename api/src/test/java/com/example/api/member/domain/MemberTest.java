package com.example.api.member.domain;

import com.example.api.common.exception.InvalidInputException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemberTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    @DisplayName("올바른 값으로 회원을 만든다")
    void create() {
        Member member = Member.create("a@b.com", "{bcrypt}xxx", "홍길동", NOW);

        assertThat(member.isNew()).isTrue();
        assertThat(member.getEmail()).isEqualTo("a@b.com");
    }

    @Test
    @DisplayName("email 형식이 틀리면 예외")
    void invalidEmail() {
        assertThatThrownBy(() -> Member.create("not-an-email", "x", "홍길동", NOW))
                .isInstanceOf(InvalidInputException.class);
    }

    @Test
    @DisplayName("원문 비밀번호는 8~64자여야 한다")
    void rawPasswordPolicy() {
        assertThatThrownBy(() -> Member.requireValidRawPassword("short"))
                .isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> Member.requireValidRawPassword("a".repeat(65)))
                .isInstanceOf(InvalidInputException.class);
        assertThatCode(() -> Member.requireValidRawPassword("password1")).doesNotThrowAnyException();
    }
}
