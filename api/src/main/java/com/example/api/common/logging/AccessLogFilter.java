package com.example.api.common.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * 요청의 시작과 끝을 기록하고, 응답 헤더 {@value TraceIds#RESPONSE_HEADER} 로 transaction id(traceId)를 돌려준다.
 *
 * <p>Spring Boot 의 {@code ServerHttpObservationFilter}(HIGHEST_PRECEDENCE + 1)가 루트 스팬을 연 뒤에
 * 돌아야 MDC 에 traceId 가 있다. 그래서 순서를 그보다 뒤로 둔다. 요청에 W3C {@code traceparent}
 * 헤더가 있으면 그 traceId 를 이어받으므로, 다른 서비스에서 넘어온 호출도 한 trace 로 이어진다.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AccessLogFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger("call-trace.http");

    /** 문서·콘솔·헬스체크·내부 진단(호출 그래프)은 로그에서 뺀다. */
    private static final List<String> EXCLUDED_PREFIXES =
            List.of("/swagger-ui", "/v3/api-docs", "/h2-console", "/actuator", "/internal", "/favicon.ico");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return EXCLUDED_PREFIXES.stream().anyMatch(uri::startsWith);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String traceId = TraceIds.currentTraceId();
        if (traceId != null) {
            response.setHeader(TraceIds.RESPONSE_HEADER, traceId);
        }
        String target = request.getMethod() + " " + request.getRequestURI()
                + (request.getQueryString() == null ? "" : "?" + request.getQueryString());
        long start = System.nanoTime();
        log.info("→ [filter] {} client={}", target, request.getRemoteAddr());
        try {
            chain.doFilter(request, response);
        } finally {
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            Object signal = request.getAttribute(ErrorSignals.REQUEST_ATTRIBUTE);
            if (signal instanceof ErrorSignals.Signal s) {
                log.info("← [filter] {} status={} {}ms category={} code={}", target, response.getStatus(), elapsedMs,
                        s.category(), s.code());
            } else {
                log.info("← [filter] {} status={} {}ms", target, response.getStatus(), elapsedMs);
            }
        }
    }
}
