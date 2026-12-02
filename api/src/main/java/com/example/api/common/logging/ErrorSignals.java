package com.example.api.common.logging;

import com.example.api.common.exception.ErrorCategory;
import io.micrometer.common.KeyValue;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.filter.ServerHttpObservationFilter;
import org.springframework.web.servlet.HandlerMapping;

/**
 * 오류 신호를 한곳에서 세 갈래(메트릭·트레이스·로그)로 남긴다. 실시간 오류 감지는 이 신호를 본다.
 *
 * <ul>
 *   <li>메트릭 {@value #METRIC}{category, code, exception, method, uri} → Prometheus {@code app_errors_total}</li>
 *   <li>HTTP 서버(루트) 스팬 속성 {@value #SPAN_CATEGORY}, {@value #SPAN_CODE} → Tempo.
 *       {@link ErrorCategory#SYSTEM} 이면 스팬 상태도 ERROR 로 바꾼다.
 *       {@code GlobalExceptionHandler} 가 예외를 삼키므로 그냥 두면 루트 스팬이 오류로 표시되지 않는다.</li>
 *   <li>로그(로거 {@code app.error}) + MDC {@value #MDC_CATEGORY}, {@value #MDC_CODE} → Loki</li>
 * </ul>
 *
 * <p>한 요청에서 신호가 여러 번 나면(예: PG 승인 후 커밋 실패로 정합성 위반 → 이어서 409 응답)
 * 메트릭·로그는 모두 남기고, 요청(스팬)의 분류는 가장 심각한 것으로 둔다.
 */
@Component
public class ErrorSignals {

    public static final String METRIC = "app.errors";
    public static final String SPAN_CATEGORY = "app.error.category";
    public static final String SPAN_CODE = "app.error.code";
    private static final String SPAN_ERROR = "error";
    public static final String MDC_CATEGORY = "errorCategory";
    public static final String MDC_CODE = "errorCode";

    /** 이 요청의 최종 분류. AccessLogFilter 가 접근 로그에 함께 남긴다. */
    public static final String REQUEST_ATTRIBUTE = ErrorSignals.class.getName() + ".signal";

    private static final String UNKNOWN = "UNKNOWN";
    private static final Logger log = LoggerFactory.getLogger("app.error");

    /** 요청 하나의 분류. */
    public record Signal(ErrorCategory category, String code) {
    }

    private final MeterRegistry meterRegistry;

    public ErrorSignals(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    /** 현재 스레드의 HTTP 요청(있으면)에 신호를 남긴다. 예외 핸들러 밖(어댑터, 트랜잭션 콜백)에서 쓴다. */
    public void record(ErrorCategory category, String code, @Nullable Throwable error, String message) {
        record(currentRequest(), category, code, error, message);
    }

    public void record(@Nullable HttpServletRequest request, ErrorCategory category, String code,
                       @Nullable Throwable error, String message) {
        meterRegistry.counter(METRIC,
                "category", category.name(),
                "code", code,
                "exception", error == null ? "none" : error.getClass().getSimpleName(),
                "method", request == null ? "NONE" : request.getMethod(),
                "uri", routeOf(request)).increment();
        if (request != null) {
            tagRequest(request, category, code, error);
        }
        log(category, code, error, message);
    }

    private static void tagRequest(HttpServletRequest request, ErrorCategory category, String code,
                                   @Nullable Throwable error) {
        Signal existing = (Signal) request.getAttribute(REQUEST_ATTRIBUTE);
        if (existing != null && !category.isMoreSevereThan(existing.category())) {
            return;
        }
        request.setAttribute(REQUEST_ATTRIBUTE, new Signal(category, code));
        ServerHttpObservationFilter.findObservationContext(request).ifPresent(context -> {
            // high cardinality 로 넣어야 스팬 속성에만 붙고 http.server.requests 메트릭 태그는 그대로다
            context.addHighCardinalityKeyValue(KeyValue.of(SPAN_CATEGORY, category.name()));
            context.addHighCardinalityKeyValue(KeyValue.of(SPAN_CODE, code));
            if (category == ErrorCategory.SYSTEM) {
                // 트레이싱 핸들러는 onError 를 거치지 않은 오류를 스팬 상태에 반영하지 않는다.
                // 대신 키가 "error" 인 값은 스팬을 ERROR 로 만든다(TracingObservationHandler#tagSpan).
                context.addHighCardinalityKeyValue(KeyValue.of(SPAN_ERROR, code));
                if (context.getError() == null) {
                    // http.server.requests 의 exception 태그용
                    context.setError(error != null ? error : new IllegalStateException(code));
                }
            }
        });
    }

    private static void log(ErrorCategory category, String code, @Nullable Throwable error, String message) {
        MDC.put(MDC_CATEGORY, category.name());
        MDC.put(MDC_CODE, code);
        try {
            switch (category) {
                case SYSTEM -> {
                    if (error != null) {
                        log.error("✕ [error] {}/{}: {}", category, code, message, error);
                    } else {
                        log.error("✕ [error] {}/{}: {}", category, code, message);
                    }
                }
                case CONCURRENCY -> log.warn("✕ [error] {}/{}: {}", category, code, message);
                default -> log.debug("· [error] {}/{}: {}", category, code, message);
            }
        } finally {
            MDC.remove(MDC_CATEGORY);
            MDC.remove(MDC_CODE);
        }
    }

    /** 매핑된 경로 패턴(/api/orders/{id}). 매핑 전에 실패했으면 UNKNOWN 으로 묶어 메트릭 라벨이 늘지 않게 한다. */
    private static String routeOf(@Nullable HttpServletRequest request) {
        if (request == null) {
            return "NONE";
        }
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return pattern instanceof String s ? s : UNKNOWN;
    }

    @Nullable
    private static HttpServletRequest currentRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        return attributes instanceof ServletRequestAttributes servlet ? servlet.getRequest() : null;
    }
}
