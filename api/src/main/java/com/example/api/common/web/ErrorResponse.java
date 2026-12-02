package com.example.api.common.web;

import com.example.api.common.logging.TraceIds;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        Map<String, String> fieldErrors,
        /** 이 요청의 transaction id(traceId). 로그에서 호출 전체를 찾을 때 쓴다. */
        String traceId
) {
    public static ErrorResponse of(int status, String error, String message) {
        return of(status, error, message, null);
    }

    public static ErrorResponse of(int status, String error, String message, Map<String, String> fieldErrors) {
        return new ErrorResponse(Instant.now(), status, error, message, fieldErrors, TraceIds.currentTraceId());
    }
}
