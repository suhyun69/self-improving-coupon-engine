package com.example.api.common.logging;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * 어느 핸들러(컨트롤러 메서드)로 매핑됐는지와, 핸들러가 예외로 끝났는지를 기록한다.
 * 필터는 URL 만, 인터셉터는 매핑 결과(경로 패턴, 메서드)까지 안다.
 */
public class CallTraceInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger("call-trace.interceptor");

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (handler instanceof HandlerMethod method) {
            log.info("→ [interceptor] pattern={} handler={}.{}",
                    request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE),
                    method.getBeanType().getSimpleName(), method.getMethod().getName());
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                Exception ex) {
        if (handler instanceof HandlerMethod method) {
            if (ex != null) {
                log.info("← [interceptor] handler={}.{} status={} error={}", method.getBeanType().getSimpleName(),
                        method.getMethod().getName(), response.getStatus(), ex.getClass().getSimpleName());
            } else {
                log.info("← [interceptor] handler={}.{} status={}", method.getBeanType().getSimpleName(),
                        method.getMethod().getName(), response.getStatus());
            }
        }
    }
}
