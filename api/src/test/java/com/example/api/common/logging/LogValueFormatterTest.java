package com.example.api.common.logging;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class LogValueFormatterTest {

    private final LogValueFormatter formatter = new LogValueFormatter(40);

    record SignUp(String email, String password) {
    }

    static class Entity {
        public Long getId() {
            return 7L;
        }
    }

    @Test
    @DisplayName("이름이 민감한 파라미터는 값을 가린다")
    void masksSensitiveParameterNames() {
        String args = formatter.formatArgs(new String[]{"email", "rawPassword"}, new Object[]{"a@b.com", "secret!!"});

        assertThat(args).isEqualTo("email=a@b.com, rawPassword=****").doesNotContain("secret!!");
    }

    @Test
    @DisplayName("record toString 안의 password=... 도 가린다")
    void masksSensitiveFieldsInText() {
        assertThat(formatter.format(new SignUp("a@b.com", "pw1234"))).contains("password=****").doesNotContain("pw1234");
    }

    @Test
    @DisplayName("컬렉션은 크기만, toString 없는 객체는 id 만, 프레임워크 응답은 상태와 본문 요약")
    void summarizes() {
        assertThat(formatter.format(List.of(1, 2, 3))).endsWith("(size=3)");
        assertThat(formatter.format(new Entity())).isEqualTo("Entity(id=7)");
        assertThat(formatter.format(Optional.of(new Entity()))).isEqualTo("Optional[Entity(id=7)]");
        assertThat(formatter.format(ResponseEntity.status(201).body(5))).isEqualTo("ResponseEntity(201, 5)");
    }

    @Test
    @DisplayName("최대 길이를 넘으면 자른다")
    void truncates() {
        assertThat(formatter.format("x".repeat(100))).startsWith("x".repeat(40)).contains("(100자)");
    }
}
