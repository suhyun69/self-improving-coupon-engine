package com.example.api.config;

import com.example.api.common.logging.CallTraceInterceptor;
import com.example.api.common.logging.CallTraceProperties;
import com.example.api.common.logging.LayerCallTracingAspect;
import com.example.api.common.logging.SqlCallTraceListener;
import com.example.api.common.logging.TransactionCallTraceListener;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 호출 추적 구성. 필터({@code AccessLogFilter})는 컴포넌트 스캔으로 등록된다.
 *
 * <pre>
 * filter → interceptor → controller → usecase ┬ tx begin/commit/rollback
 *                                             └ service → adapter(port) → sql
 * </pre>
 */
@Configuration
@EnableConfigurationProperties(CallTraceProperties.class)
public class CallTraceConfig implements WebMvcConfigurer {

    @Bean
    public LayerCallTracingAspect layerCallTracingAspect(ObjectProvider<ObservationRegistry> registry,
                                                         CallTraceProperties properties) {
        return new LayerCallTracingAspect(registry, properties);
    }

    /** datasource-micrometer 가 QueryExecutionListener 빈을 프록시 데이터소스에 붙인다. */
    @Bean
    public SqlCallTraceListener sqlCallTraceListener(
            @Value("${jdbc.datasource-proxy.slow-query.threshold:300}") long slowQueryThresholdMs,
            CallTraceProperties properties) {
        return new SqlCallTraceListener(slowQueryThresholdMs, properties.maxValueLength());
    }

    /** Spring Boot 가 TransactionExecutionListener 빈을 트랜잭션 매니저에 붙인다. */
    @Bean
    public TransactionCallTraceListener transactionCallTraceListener() {
        return new TransactionCallTraceListener();
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new CallTraceInterceptor())
                .addPathPatterns("/**")
                .excludePathPatterns("/swagger-ui/**", "/v3/api-docs/**", "/h2-console/**", "/actuator/**", "/internal/**");
    }
}
