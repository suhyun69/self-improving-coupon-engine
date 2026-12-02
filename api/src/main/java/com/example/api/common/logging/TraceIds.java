package com.example.api.common.logging;

import org.slf4j.MDC;

/**
 * 로그·응답에 쓰는 추적 키 이름.
 *
 * <p>transaction id 는 OpenTelemetry 의 traceId 를 그대로 쓴다. 따로 만들지 않으므로
 * 로그(Loki)·트레이스(Tempo)·응답 헤더가 같은 값으로 이어진다.
 */
public final class TraceIds {

    /** 응답 헤더. 클라이언트가 문의할 때 이 값을 주면 호출 전체를 찾을 수 있다. */
    public static final String RESPONSE_HEADER = "X-Transaction-Id";

    /** Micrometer Tracing 이 MDC 에 넣는 키. */
    public static final String MDC_TRACE_ID = "traceId";
    public static final String MDC_SPAN_ID = "spanId";

    /** 계층 호출 깊이. 사람이 읽는 로그에서 들여쓰기에 쓴다. */
    public static final String MDC_DEPTH = "callDepth";

    private TraceIds() {
    }

    /** 현재 스레드의 traceId. 추적 중이 아니면 null. */
    public static String currentTraceId() {
        String traceId = MDC.get(MDC_TRACE_ID);
        return (traceId == null || traceId.isBlank()) ? null : traceId;
    }
}
