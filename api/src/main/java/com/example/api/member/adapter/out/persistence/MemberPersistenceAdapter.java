package com.example.api.member.adapter.out.persistence;

import com.example.api.member.application.port.out.MemberRepositoryPort;
import com.example.api.member.domain.Member;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class MemberPersistenceAdapter implements MemberRepositoryPort {

    private final MemberJpaRepository jpaRepository;

    MemberPersistenceAdapter(MemberJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Member save(Member member) {
        if (!member.isNew()) {
            // 회원 정보 수정 기능이 아직 없다. 생기면 기존 행을 읽어 변경분만 반영한다.
            throw new UnsupportedOperationException("회원 수정은 아직 지원하지 않습니다.");
        }
        MemberJpaEntity saved = jpaRepository.save(new MemberJpaEntity(
                member.getEmail(), member.getEncodedPassword(), member.getName(), member.getCreatedAt()));
        return toDomain(saved);
    }

    @Override
    public Optional<Member> findById(Long id) {
        return jpaRepository.findById(id).map(MemberPersistenceAdapter::toDomain);
    }

    @Override
    public boolean existsById(Long id) {
        return jpaRepository.existsById(id);
    }

    @Override
    public boolean existsByEmail(String email) {
        return jpaRepository.existsByEmail(email);
    }

    private static Member toDomain(MemberJpaEntity entity) {
        return Member.reconstitute(entity.getId(), entity.getEmail(), entity.getPassword(),
                entity.getName(), entity.getCreatedAt());
    }
}
