package com.example.api.member.application;

import com.example.api.member.application.port.out.MemberRepositoryPort;
import com.example.api.member.application.port.out.PasswordEncoderPort;
import com.example.api.member.domain.DuplicateEmailException;
import com.example.api.member.domain.Member;
import com.example.api.member.domain.MemberNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * 회원 도메인 서비스. 트랜잭션은 호출자(유스케이스)가 연다.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class MemberService {

    private final MemberRepositoryPort repository;
    private final PasswordEncoderPort passwordEncoder;
    private final Clock clock;

    public MemberService(MemberRepositoryPort repository, PasswordEncoderPort passwordEncoder, Clock clock) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    public Member signUp(String email, String rawPassword, String name) {
        Member.requireValidRawPassword(rawPassword);
        if (repository.existsByEmail(email)) {
            throw new DuplicateEmailException(email);
        }
        Member member = Member.create(email, passwordEncoder.encode(rawPassword), name, Instant.now(clock));
        return repository.save(member);
    }

    public Member getById(Long id) {
        return repository.findById(id).orElseThrow(() -> new MemberNotFoundException(id));
    }

    /** 다른 도메인 작업 전에 회원 존재만 확인할 때 쓴다. */
    public void ensureExists(Long id) {
        if (id == null || !repository.existsById(id)) {
            throw new MemberNotFoundException(id);
        }
    }
}
