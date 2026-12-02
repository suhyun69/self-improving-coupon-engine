package com.example.api.member.domain;

import com.example.api.common.exception.ConflictException;

public class DuplicateEmailException extends ConflictException {

    public DuplicateEmailException(String email) {
        super("이미 가입된 email입니다. email=" + email);
    }
}
