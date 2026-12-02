package com.example.api.common.logging;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 호출 추적 로그 설정. {@code app.call-trace.*}
 *
 * @param enabled      계층별 호출 로그·스팬 생성 여부
 * @param logArgs      인자 값 기록 여부
 * @param logResult    반환 값 요약 기록 여부
 * @param maxValueLength 인자/반환 값 한 개당 최대 길이(넘으면 자른다)
 */
@ConfigurationProperties(prefix = "app.call-trace")
public record CallTraceProperties(
        Boolean enabled,
        Boolean logArgs,
        Boolean logResult,
        Integer maxValueLength
) {
    public CallTraceProperties {
        enabled = enabled == null || enabled;
        logArgs = logArgs == null || logArgs;
        logResult = logResult == null || logResult;
        maxValueLength = maxValueLength == null ? 300 : maxValueLength;
    }
}
