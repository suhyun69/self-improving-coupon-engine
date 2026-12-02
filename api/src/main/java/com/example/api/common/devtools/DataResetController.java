package com.example.api.common.devtools;

import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 개발용 데이터 초기화. 스키마를 지우고 Flyway 마이그레이션으로 다시 만든다.
 * 모든 테이블이 비고, id 는 1 부터 다시 시작한다.
 *
 * <p>대시보드가 시나리오를 실행하기 전에 부른다. 같은 시나리오를 몇 번 돌려도 결과가 같도록 하기 위해서다.
 *
 * <p>모든 데이터를 지우므로 {@code app.dev-tools.data-reset=true} 일 때만 빈이 등록된다(기본 false).
 * 로컬 실행 스크립트(scripts/api.sh)만 켠다. 운영에서는 절대 켜지 않는다.
 */
@RestController
@ConditionalOnProperty(name = "app.dev-tools.data-reset", havingValue = "true")
public class DataResetController {

    public static final String PATH = "/internal/data-reset";
    private static final Logger log = LoggerFactory.getLogger(DataResetController.class);

    private final Flyway flyway;

    public DataResetController(Flyway flyway) {
        // spring.flyway.clean-disabled(기본 true)는 그대로 두고, 이 기능에서만 clean 을 허용한다
        this.flyway = Flyway.configure()
                .configuration(flyway.getConfiguration())
                .cleanDisabled(false)
                .load();
    }

    public record ResetResult(int migrationsApplied) {
    }

    @PostMapping(PATH)
    public synchronized ResetResult reset() {
        log.warn("데이터 초기화: 스키마를 지우고 마이그레이션을 다시 적용한다");
        flyway.clean();
        int applied = flyway.migrate().migrationsExecuted;
        return new ResetResult(applied);
    }
}
