package com.example.api.member.application.port.out;

import com.example.api.member.domain.Member;

import java.util.Optional;

public interface MemberRepositoryPort {

    Member save(Member member);

    Optional<Member> findById(Long id);

    boolean existsById(Long id);

    boolean existsByEmail(String email);
}
