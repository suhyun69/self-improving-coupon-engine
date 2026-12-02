package com.example.api.common.logging;

import io.micrometer.common.KeyValues;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

import java.util.Arrays;

/**
 * controller → usecase → domain service → port/adapter 의 모든 빈 호출을 기록하고,
 * 호출마다 Micrometer Observation(= OpenTelemetry 스팬)을 하나씩 연다.
 *
 * <p>스팬이 부모-자식으로 이어지므로 같은 요청의 모든 로그가 같은 traceId 를 갖고, spanId 로
 * 호출 트리를 복원할 수 있다. 지금은 스팬을 내보내지 않지만 OTLP exporter 를 붙이면 그대로 Tempo 등에 보인다.
 *
 * <p>트랜잭션 프록시보다 바깥에서 돌도록 우선순위를 높게 둔다. 그래서 유스케이스 진입 로그 → 트랜잭션 시작 →
 * ... → 커밋/롤백 → 유스케이스 종료 로그 순서로 남는다.
 *
 * <p>대상은 패키지 이름으로만 고른다. common 이 개별 도메인 타입을 import 하지 않기 위해서다.
 */
@Aspect
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
public class LayerCallTracingAspect {

    /** 스팬/메트릭 이름. 메트릭은 app.layer.call (layer, class, method 태그)로 쌓인다. */
    public static final String OBSERVATION_NAME = "app.layer.call";

    private static final Logger log = LoggerFactory.getLogger("call-trace.layer");
    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

    private final ObjectProvider<ObservationRegistry> registryProvider;
    private final CallTraceProperties properties;
    private final LogValueFormatter formatter;

    public LayerCallTracingAspect(ObjectProvider<ObservationRegistry> registryProvider,
                                  CallTraceProperties properties) {
        this.registryProvider = registryProvider;
        this.properties = properties;
        this.formatter = new LogValueFormatter(properties.maxValueLength());
    }

    @Pointcut("within(com.example.api.controller..*) "
            + "&& @within(org.springframework.web.bind.annotation.RestController)")
    void controller() {
    }

    @Pointcut("within(com.example.api.usecase..impl..*)")
    void usecase() {
    }

    @Pointcut("within(com.example.api..application..*) && @within(org.springframework.stereotype.Service)")
    void domainService() {
    }

    @Pointcut("within(com.example.api..adapter..*) && @within(org.springframework.stereotype.Component)")
    void adapter() {
    }

    @Pointcut("execution(public * *(..))")
    void publicMethod() {
    }

    @Around("publicMethod() && (controller() || usecase() || domainService() || adapter())")
    public Object trace(ProceedingJoinPoint pjp) throws Throwable {
        if (!properties.enabled()) {
            return pjp.proceed();
        }
        MethodSignature signature = (MethodSignature) pjp.getSignature();
        Class<?> targetClass = pjp.getTarget().getClass();
        String className = targetClass.getSimpleName();
        String methodName = signature.getMethod().getName();
        Layer layer = Layer.of(targetClass.getPackageName());
        String port = layer == Layer.ADAPTER ? portOf(targetClass) : null;
        String label = "[" + layer.label + "] " + className + "." + methodName;
        String portSuffix = port == null ? "" : " port=" + port;

        Observation observation = Observation.createNotStarted(OBSERVATION_NAME,
                        registryProvider.getIfAvailable(() -> ObservationRegistry.NOOP))
                .contextualName(className + "." + methodName)   // 스팬 이름 (계층은 layer 속성)
                .lowCardinalityKeyValues(KeyValues.of(
                        "layer", layer.label,
                        "class", className,
                        "method", methodName,
                        "port", port == null ? "none" : port))
                .start();

        int depth = DEPTH.get();
        String indent = "  ".repeat(depth);
        DEPTH.set(depth + 1);
        String previousDepth = MDC.get(TraceIds.MDC_DEPTH);
        long start = System.nanoTime();
        try (Observation.Scope ignored = observation.openScope()) {
            MDC.put(TraceIds.MDC_DEPTH, String.valueOf(depth));
            if (properties.logArgs()) {
                log.info("{}→ {}({}){}", indent, label,
                        formatter.formatArgs(signature.getParameterNames(), pjp.getArgs()), portSuffix);
            } else {
                log.info("{}→ {}(){}", indent, label, portSuffix);
            }

            Object result = pjp.proceed();

            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            if (properties.logResult() && signature.getReturnType() != void.class) {
                String shown = isSensitive(className, methodName) ? LogValueFormatter.MASK : formatter.format(result);
                log.info("{}← {} {}ms{} result={}", indent, label, elapsedMs, portSuffix, shown);
            } else {
                log.info("{}← {} {}ms{}", indent, label, elapsedMs, portSuffix);
            }
            return result;
        } catch (Throwable e) {
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            observation.error(e);
            log.info("{}✕ {} {}ms{} error={}: {}", indent, label, elapsedMs, portSuffix,
                    e.getClass().getSimpleName(), e.getMessage());
            throw e;
        } finally {
            observation.stop();
            DEPTH.set(depth);
            if (depth == 0) {
                DEPTH.remove();
            }
            if (previousDepth == null) {
                MDC.remove(TraceIds.MDC_DEPTH);
            } else {
                MDC.put(TraceIds.MDC_DEPTH, previousDepth);
            }
        }
    }

    /** 어댑터가 구현한 포트 인터페이스 이름. 포트 → 어댑터 연결을 로그에 드러낸다. */
    private static String portOf(Class<?> adapterClass) {
        return Arrays.stream(adapterClass.getInterfaces())
                .map(Class::getSimpleName)
                .filter(name -> name.endsWith("Port"))
                .findFirst()
                .orElse(null);
    }

    /** 비밀번호 인코딩처럼 결과 자체가 민감한 호출. */
    private static boolean isSensitive(String className, String methodName) {
        return LogValueFormatter.isSensitiveName(className) || LogValueFormatter.isSensitiveName(methodName)
                || "encode".equals(methodName);
    }

    enum Layer {
        CONTROLLER("controller"),
        USECASE("usecase"),
        SERVICE("service"),
        ADAPTER("adapter"),
        OTHER("other");

        final String label;

        Layer(String label) {
            this.label = label;
        }

        static Layer of(String packageName) {
            if (packageName.contains(".controller")) {
                return CONTROLLER;
            }
            if (packageName.contains(".usecase.")) {
                return USECASE;
            }
            if (packageName.contains(".application")) {
                return SERVICE;
            }
            if (packageName.contains(".adapter.")) {
                return ADAPTER;
            }
            return OTHER;
        }
    }
}
