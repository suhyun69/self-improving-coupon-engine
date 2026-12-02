package com.example.api.common.web;

import com.example.api.common.exception.BusinessException;
import com.example.api.common.exception.ErrorCategory;
import com.example.api.common.exception.ErrorCode;
import com.example.api.common.logging.ErrorSignals;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 애플리케이션 전역 예외 처리.
 *
 * <p>개별 도메인 예외(ProductNotFoundException 등)를 알지 못한다.
 * 공통 타입 {@link BusinessException} 하나만 처리하므로 도메인이 늘어도 이 파일은 그대로다.
 * HTTP로의 번역은 여기서만 일어나고, 도메인/유스케이스 계층은 HTTP를 모른다.
 *
 * <p>모든 오류는 {@link ErrorCategory}(누구 잘못인가)와 코드로 분류해 {@link ErrorSignals} 로 남긴다.
 * 업무 예외의 코드는 예외 클래스 이름에서 만든다(InsufficientStockException → INSUFFICIENT_STOCK).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    static final String MALFORMED_BODY = "MALFORMED_BODY";
    static final String TYPE_MISMATCH = "TYPE_MISMATCH";
    static final String OPTIMISTIC_LOCK = "OPTIMISTIC_LOCK";
    static final String UNHANDLED_ILLEGAL_ARGUMENT = "UNHANDLED_ILLEGAL_ARGUMENT";
    static final String UNHANDLED_EXCEPTION = "UNHANDLED_EXCEPTION";

    private static final Pattern CAMEL_BOUNDARY = Pattern.compile("(?<=[a-z0-9])(?=[A-Z])");

    private final ErrorSignals signals;

    public GlobalExceptionHandler(ErrorSignals signals) {
        this.signals = signals;
    }

    /** 모든 업무 예외의 단일 진입점. */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusiness(BusinessException e, HttpServletRequest request) {
        ErrorCode errorCode = e.getErrorCode();
        HttpStatus status = toHttpStatus(errorCode);
        String code = codeOf(e);
        signals.record(request, errorCode.getCategory(), code, e, e.getMessage());
        return ResponseEntity.status(status)
                .body(ErrorResponse.of(status.value(), errorCode.getTitle(), code, e.getMessage()));
    }

    /** @Valid 검증 실패. 어느 필드가 왜 틀렸는지 함께 돌려준다. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException e,
                                                          HttpServletRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError fieldError : e.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }
        signals.record(request, ErrorCategory.CLIENT, VALIDATION_FAILED, e, "fields=" + fieldErrors.keySet());
        return ResponseEntity.badRequest()
                .body(ErrorResponse.of(400, ErrorCode.INVALID_INPUT.getTitle(), VALIDATION_FAILED,
                        "요청 값이 올바르지 않습니다.", fieldErrors));
    }

    /** 본문 JSON이 깨졌거나 타입이 맞지 않는 경우. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException e,
                                                              HttpServletRequest request) {
        signals.record(request, ErrorCategory.CLIENT, MALFORMED_BODY, e, e.getMessage());
        return ResponseEntity.badRequest()
                .body(ErrorResponse.of(400, ErrorCode.INVALID_INPUT.getTitle(), MALFORMED_BODY,
                        "요청 본문을 읽을 수 없습니다."));
    }

    /** 경로 변수/쿼리 파라미터 타입 불일치(예: /api/products/abc). */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException e,
                                                            HttpServletRequest request) {
        signals.record(request, ErrorCategory.CLIENT, TYPE_MISMATCH, e, "param=" + e.getName());
        return ResponseEntity.badRequest()
                .body(ErrorResponse.of(400, ErrorCode.INVALID_INPUT.getTitle(), TYPE_MISMATCH,
                        "'" + e.getName() + "' 값이 올바르지 않습니다."));
    }

    /**
     * 낙관적 락 충돌. 같은 행(재고, 쿠폰 발급 수량 등)을 동시에 고치다 나중 쪽이 진 경우다.
     * 도메인 예외가 아니라 영속성 계층이 던지는 예외라 여기서 409로 번역한다.
     * 클라이언트 잘못이 아니라 서버의 동시성 처리 한계이므로 CONCURRENCY 로 분류한다.
     */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleOptimisticLock(OptimisticLockingFailureException e,
                                                              HttpServletRequest request) {
        signals.record(request, ErrorCategory.CONCURRENCY, OPTIMISTIC_LOCK, e, e.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorResponse.of(409, ErrorCode.CONFLICT.getTitle(), OPTIMISTIC_LOCK,
                        "다른 요청과 동시에 처리되어 실패했습니다. 다시 시도해 주세요."));
    }

    /**
     * 업무 예외로 분류되지 않은 잘못된 인자. 응답은 400 이지만, 업무 예외로 바꾸지 않은 코드 경로가
     * 있다는 뜻이라 SYSTEM 으로 남긴다.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgument(IllegalArgumentException e,
                                                               HttpServletRequest request) {
        signals.record(request, ErrorCategory.SYSTEM, UNHANDLED_ILLEGAL_ARGUMENT, e, e.getMessage());
        return ResponseEntity.badRequest()
                .body(ErrorResponse.of(400, ErrorCode.INVALID_INPUT.getTitle(), UNHANDLED_ILLEGAL_ARGUMENT,
                        e.getMessage()));
    }

    /** 마지막 안전망. 내부 메시지를 그대로 노출하지 않는다. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception e, HttpServletRequest request) {
        signals.record(request, ErrorCategory.SYSTEM, UNHANDLED_EXCEPTION, e, "처리되지 않은 예외");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponse.of(500, ErrorCode.INTERNAL_ERROR.getTitle(), UNHANDLED_EXCEPTION,
                        "서버 내부 오류가 발생했습니다."));
    }

    /** 에러 분류 → HTTP 상태 코드 번역. 애플리케이션에서 이 매핑이 존재하는 유일한 지점이다. */
    private HttpStatus toHttpStatus(ErrorCode errorCode) {
        return switch (errorCode) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case INVALID_INPUT -> HttpStatus.BAD_REQUEST;
            case CONFLICT -> HttpStatus.CONFLICT;
            case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }

    /** InsufficientStockException → INSUFFICIENT_STOCK. 공통 타입을 직접 던졌으면 ErrorCode 이름을 쓴다. */
    static String codeOf(BusinessException e) {
        String name = e.getClass().getSimpleName();
        if (name.isEmpty() || e.getClass().getPackageName().startsWith(BusinessException.class.getPackageName())) {
            return e.getErrorCode().name();
        }
        if (name.endsWith("Exception")) {
            name = name.substring(0, name.length() - "Exception".length());
        }
        return CAMEL_BOUNDARY.matcher(name).replaceAll("_").toUpperCase();
    }
}
