package com.example.api.config;

import com.example.api.common.logging.LayerCallTracingAspect;
import io.micrometer.observation.Observation;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.handler.DefaultTracingObservationHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * 계층 호출 스팬의 이름을 {@code ProductService.decreaseStock} 처럼 그대로 쓴다.
 *
 * <p>Micrometer 는 스팬 이름을 항상 소문자-하이픈으로 바꾼다({@code product-service.decrease-stock}).
 * Tempo 에서 클래스·메서드 이름을 그대로 검색하고 읽을 수 있도록, Spring Boot 의 기본 핸들러
 * ({@code @ConditionalOnMissingBean})를 이 하위 클래스로 바꾼다. 다른 스팬(HTTP, JDBC)의 이름은 그대로다.
 */
@Configuration
public class TracingConfig {

    /** MicrometerTracingAutoConfiguration.DEFAULT_TRACING_OBSERVATION_HANDLER_ORDER 와 같은 순서. */
    private static final int DEFAULT_TRACING_HANDLER_ORDER = Ordered.LOWEST_PRECEDENCE - 1000;

    @Bean
    @Order(DEFAULT_TRACING_HANDLER_ORDER)
    public DefaultTracingObservationHandler defaultTracingObservationHandler(Tracer tracer) {
        return new LayerSpanNamingTracingObservationHandler(tracer);
    }

    static final class LayerSpanNamingTracingObservationHandler extends DefaultTracingObservationHandler {

        LayerSpanNamingTracingObservationHandler(Tracer tracer) {
            super(tracer);
        }

        @Override
        public String getSpanName(Observation.Context context) {
            if (LayerCallTracingAspect.OBSERVATION_NAME.equals(context.getName())
                    && context.getContextualName() != null) {
                return context.getContextualName();
            }
            return super.getSpanName(context);
        }
    }
}
