package com.example.api.usecase.member.impl;

import com.example.api.member.application.MemberService;
import com.example.api.usecase.member.SignUpUseCase;
import com.example.api.usecase.member.dto.MemberAppResponse;
import com.example.api.usecase.member.dto.SignUpAppRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SignUpUseCaseImpl implements SignUpUseCase {

    private final MemberService memberService;

    public SignUpUseCaseImpl(MemberService memberService) {
        this.memberService = memberService;
    }

    @Override
    @Transactional
    public MemberAppResponse signUp(SignUpAppRequest request) {
        return MemberAppResponse.from(
                memberService.signUp(request.email(), request.password(), request.name()));
    }
}
