package com.example.api.common.logging;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 이 어댑터가 앱 밖의 시스템(PG, 메일, 외부 API 등)을 부른다는 표시.
 *
 * <p>호출 그래프({@code /internal/call-graph})에서 어댑터 → 외부 시스템 노드로 이어진다.
 * DB 는 Spring Data 리포지토리 의존으로 자동 판별하므로 붙이지 않는다.
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ExternalSystem {

    /** 그래프에 표시할 외부 시스템 이름. 예: "PG" */
    String value();
}
