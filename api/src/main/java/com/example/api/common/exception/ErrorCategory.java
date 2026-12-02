package com.example.api.common.exception;

/**
 * 오류가 "누구 잘못인가"에 따른 분류. 오류 감지(알림·대시보드)는 이 값으로 거른다.
 *
 * <p>호출자(시뮬레이터, 실제 클라이언트)가 일부러 잘못 보낸 요청인지 서버는 알 수 없다.
 * 그래서 의도 대신 책임으로 나눈다. 클라이언트 잘못에 맞는 4xx로 답했다면 서버는 정상 동작한 것이고,
 * 감지할 대상은 서버 잘못({@link #CONCURRENCY}, {@link #SYSTEM})뿐이다.
 *
 * <p>선언 순서가 심각도 순서다. 한 요청에서 여러 분류가 나오면 더 심각한 쪽이 요청의 분류가 된다.
 */
public enum ErrorCategory {

    /** 요청 자체가 잘못됨(검증 실패, 없는 리소스, 깨진 본문). 정상 거절. */
    CLIENT,

    /** 요청은 올바르나 업무 규칙상 거절(재고 부족, 쿠폰 소진, 이미 결제됨). 정상 거절. */
    BUSINESS,

    /** 동시에 처리되던 다른 요청과 충돌(낙관적 락). 서버 쪽 원인. 비율을 감시한다. */
    CONCURRENCY,

    /** 처리되지 않은 예외나 정합성 위반. 항상 버그다. */
    SYSTEM;

    /** 서버 잘못인가. 감지·알림 대상. */
    public boolean isServerFault() {
        return this == CONCURRENCY || this == SYSTEM;
    }

    public boolean isMoreSevereThan(ErrorCategory other) {
        return other == null || ordinal() > other.ordinal();
    }
}
