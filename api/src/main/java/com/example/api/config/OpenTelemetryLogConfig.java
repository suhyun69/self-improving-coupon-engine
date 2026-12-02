package com.example.api.config;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;

/**
 * logback-spring.xml 의 OTEL 어펜더를 Spring Boot 가 만든 OpenTelemetry SDK 에 연결한다.
 *
 * <p>SDK 의 로그 exporter 는 {@code management.otlp.logging.endpoint} 가 있을 때만 생기므로(otel 프로필),
 * 기본 실행에서는 어펜더가 연결돼도 로그가 밖으로 나가지 않는다.
 */
@Configuration
public class OpenTelemetryLogConfig implements InitializingBean {

    private final ObjectProvider<OpenTelemetry> openTelemetry;

    public OpenTelemetryLogConfig(ObjectProvider<OpenTelemetry> openTelemetry) {
        this.openTelemetry = openTelemetry;
    }

    @Override
    public void afterPropertiesSet() {
        openTelemetry.ifAvailable(OpenTelemetryAppender::install);
    }
}
