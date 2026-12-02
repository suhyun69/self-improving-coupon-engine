package com.example.api.common.exception;

/**
 * 현재 상태에서 요청을 수행할 수 없을 때의 공통 예외. 각 도메인은 이 타입을 상속한다.
 *
 * <p>예: 재고 부족, 이미 사용한 쿠폰, 결제할 수 없는 주문 상태.
 */
public class ConflictException extends BusinessException {

    public ConflictException(String message) {
        super(ErrorCode.CONFLICT, message);
    }
}
