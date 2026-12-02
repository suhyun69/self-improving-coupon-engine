package com.example.api.usecase.member;

import com.example.api.usecase.member.dto.MemberAppResponse;

public interface ReadMemberUseCase {

    MemberAppResponse readById(Long id);
}
