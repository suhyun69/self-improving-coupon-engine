package com.example.api.member.application;

import com.example.api.member.application.port.out.MemberRepositoryPort;
import com.example.api.member.application.port.out.PasswordEncoderPort;
import com.example.api.member.domain.DuplicateEmailException;
import com.example.api.member.domain.Member;
import com.example.api.member.domain.MemberNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemberServiceTest {

    private MemberService service;

    @BeforeEach
    void setUp() {
        service = new MemberService(new FakeMemberRepository(), new PlainEncoder(),
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    @DisplayName("가입하면 비밀번호는 인코딩된 값으로 저장된다")
    void signUp() {
        Member member = service.signUp("a@b.com", "password1", "홍길동");

        assertThat(member.getId()).isNotNull();
        assertThat(member.getEncodedPassword()).isEqualTo("enc:password1");
    }

    @Test
    @DisplayName("같은 email 로 두 번 가입할 수 없다")
    void duplicateEmail() {
        service.signUp("a@b.com", "password1", "홍길동");

        assertThatThrownBy(() -> service.signUp("a@b.com", "password2", "임꺽정"))
                .isInstanceOf(DuplicateEmailException.class);
    }

    @Test
    @DisplayName("없는 회원은 ensureExists 에서 걸린다")
    void ensureExists() {
        assertThatThrownBy(() -> service.ensureExists(999L)).isInstanceOf(MemberNotFoundException.class);
    }

    private static final class PlainEncoder implements PasswordEncoderPort {
        @Override
        public String encode(String rawPassword) {
            return "enc:" + rawPassword;
        }

        @Override
        public boolean matches(String rawPassword, String encodedPassword) {
            return encode(rawPassword).equals(encodedPassword);
        }
    }

    private static final class FakeMemberRepository implements MemberRepositoryPort {
        private final Map<Long, Member> store = new HashMap<>();
        private final AtomicLong sequence = new AtomicLong();

        @Override
        public Member save(Member m) {
            Member saved = Member.reconstitute(sequence.incrementAndGet(), m.getEmail(), m.getEncodedPassword(),
                    m.getName(), m.getCreatedAt());
            store.put(saved.getId(), saved);
            return saved;
        }

        @Override
        public Optional<Member> findById(Long id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public boolean existsById(Long id) {
            return store.containsKey(id);
        }

        @Override
        public boolean existsByEmail(String email) {
            return store.values().stream().anyMatch(m -> m.getEmail().equals(email));
        }
    }
}
