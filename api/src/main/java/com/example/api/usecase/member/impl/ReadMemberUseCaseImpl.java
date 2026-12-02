package com.example.api.usecase.member.impl;

import com.example.api.member.application.MemberService;
import com.example.api.usecase.member.ReadMemberUseCase;
import com.example.api.usecase.member.dto.MemberAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReadMemberUseCaseImpl implements ReadMemberUseCase {

    private final MemberService memberService;

    public ReadMemberUseCaseImpl(MemberService memberService) {
        this.memberService = memberService;
    }

    @Override
    @Transactional(readOnly = true)
    public MemberAppResponse readById(Long id) {
        return MemberAppResponse.from(memberService.getById(id));
    }
}
