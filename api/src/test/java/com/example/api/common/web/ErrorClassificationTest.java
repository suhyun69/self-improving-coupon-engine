package com.example.api.common.web;

import com.example.api.common.exception.ConflictException;
import com.example.api.common.exception.ErrorCategory;
import com.example.api.common.exception.NotFoundException;
import com.example.api.common.logging.ErrorSignals;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 오류가 "누구 잘못인가"로 분류되는지 본다. 서버 잘못(CONCURRENCY·SYSTEM)만 감지 대상이다.
 */
class ErrorClassificationTest {

    private MeterRegistry meterRegistry;
    private ErrorSignals signals;
    private GlobalExceptionHandler handler;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        signals = new ErrorSignals(meterRegistry);
        handler = new GlobalExceptionHandler(signals);
        request = new MockHttpServletRequest("POST", "/api/orders");
    }

    private double count(String category, String code) {
        var counter = meterRegistry.find(ErrorSignals.METRIC).tags("category", category, "code", code).counter();
        return counter == null ? 0 : counter.count();
    }

    private ErrorSignals.Signal signalOf(MockHttpServletRequest req) {
        return (ErrorSignals.Signal) req.getAttribute(ErrorSignals.REQUEST_ATTRIBUTE);
    }

    @Test
    @DisplayName("낙관적 락 충돌은 409 이지만 업무 거절이 아니라 CONCURRENCY 다")
    void optimisticLockIsConcurrency() {
        ResponseEntity<ErrorResponse> response =
                handler.handleOptimisticLock(new OptimisticLockingFailureException("stale"), request);

        assertThat(response.getStatusCode().value()).isEqualTo(409);
        assertThat(response.getBody().code()).isEqualTo("OPTIMISTIC_LOCK");
        assertThat(signalOf(request).category()).isEqualTo(ErrorCategory.CONCURRENCY);
        assertThat(count("CONCURRENCY", "OPTIMISTIC_LOCK")).isEqualTo(1);
    }

    @Test
    @DisplayName("처리되지 않은 예외는 SYSTEM 이고, 응답에는 내부 정보 대신 코드만 나간다")
    void unhandledIsSystem() {
        ResponseEntity<ErrorResponse> response =
                handler.handleUnexpected(new ArithmeticException("long overflow"), request);

        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getBody().code()).isEqualTo("UNHANDLED_EXCEPTION");
        assertThat(response.getBody().message()).doesNotContain("overflow");
        assertThat(signalOf(request).category()).isEqualTo(ErrorCategory.SYSTEM);
        assertThat(meterRegistry.find(ErrorSignals.METRIC).tags("exception", "ArithmeticException").counter())
                .isNotNull();
    }

    @Test
    @DisplayName("업무 예외로 바꾸지 않은 IllegalArgumentException 은 400 으로 답하되 SYSTEM 으로 남긴다")
    void unhandledIllegalArgumentIsSystem() {
        ResponseEntity<ErrorResponse> response = handler.handleIllegalArgument(new IllegalArgumentException("x"), request);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(signalOf(request).category()).isEqualTo(ErrorCategory.SYSTEM);
    }

    @Test
    @DisplayName("한 요청에서 신호가 여러 번 나면 요청의 분류는 가장 심각한 것으로 남는다")
    void mostSevereSignalWins() {
        signals.record(request, ErrorCategory.SYSTEM, "ORPHAN_PG_APPROVAL", null, "PG 승인 후 롤백");
        handler.handleOptimisticLock(new OptimisticLockingFailureException("stale"), request);

        assertThat(signalOf(request)).isEqualTo(new ErrorSignals.Signal(ErrorCategory.SYSTEM, "ORPHAN_PG_APPROVAL"));
        // 메트릭은 두 사건을 모두 센다
        assertThat(count("SYSTEM", "ORPHAN_PG_APPROVAL")).isEqualTo(1);
        assertThat(count("CONCURRENCY", "OPTIMISTIC_LOCK")).isEqualTo(1);
    }

    @Test
    @DisplayName("업무 예외 코드는 클래스 이름에서, 공통 타입을 직접 던지면 ErrorCode 이름에서 만든다")
    void businessCodeIsDerivedFromClassName() {
        class InsufficientStockException extends ConflictException {
            InsufficientStockException() {
                super("재고 부족");
            }
        }
        assertThat(GlobalExceptionHandler.codeOf(new InsufficientStockException())).isEqualTo("INSUFFICIENT_STOCK");
        assertThat(GlobalExceptionHandler.codeOf(new ConflictException("x"))).isEqualTo("CONFLICT");
        assertThat(GlobalExceptionHandler.codeOf(NotFoundException.of("Product", 1))).isEqualTo("NOT_FOUND");
    }

    @Test
    @DisplayName("정상 거절(CLIENT·BUSINESS)은 서버 잘못이 아니다")
    void onlyServerFaultsAreDetectionTargets() {
        assertThat(ErrorCategory.CLIENT.isServerFault()).isFalse();
        assertThat(ErrorCategory.BUSINESS.isServerFault()).isFalse();
        assertThat(ErrorCategory.CONCURRENCY.isServerFault()).isTrue();
        assertThat(ErrorCategory.SYSTEM.isServerFault()).isTrue();
    }
}
