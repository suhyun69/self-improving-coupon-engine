package com.example.api.usecase.member;

import com.example.api.usecase.member.dto.MemberAppResponse;
import com.example.api.usecase.member.dto.SignUpAppRequest;

/** 회원가입. */
public interface SignUpUseCase {

    MemberAppResponse signUp(SignUpAppRequest request);
}
