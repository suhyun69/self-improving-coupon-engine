package com.example.api.common.devtools;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DataResetControllerTest {

    private static final String SIGN_UP = """
            {"email": "reset@example.com", "password": "password123", "name": "초기화"}
            """;

    /** 다른 테스트의 데이터를 지우지 않도록 따로 인메모리 DB 를 쓴다 */
    @Nested
    @SpringBootTest(properties = {
            "app.dev-tools.data-reset=true",
            "spring.datasource.url=jdbc:h2:mem:data-reset-test;DB_CLOSE_DELAY=-1"
    })
    @AutoConfigureMockMvc
    class 켜져_있으면 {

        @Autowired
        private MockMvc mockMvc;

        @Test
        @DisplayName("모든 데이터를 지우고 id 를 1 부터 다시 매긴다")
        void resetsAllData() throws Exception {
            mockMvc.perform(post("/api/members").contentType(MediaType.APPLICATION_JSON).content(SIGN_UP))
                    .andExpect(status().isCreated());

            mockMvc.perform(post(DataResetController.PATH))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.migrationsApplied").value(1));

            mockMvc.perform(get("/api/members/1")).andExpect(status().isNotFound());
            // 같은 이메일로 다시 가입할 수 있고, id 는 1 부터 시작한다
            mockMvc.perform(post("/api/members").contentType(MediaType.APPLICATION_JSON).content(SIGN_UP))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").value(1));
        }
    }

    @Nested
    @SpringBootTest
    class 기본값이면 {

        @Autowired
        private ApplicationContext context;

        @Test
        @DisplayName("빈이 등록되지 않아 엔드포인트가 없다")
        void disabledByDefault() {
            assertThat(context.getBeanNamesForType(DataResetController.class)).isEmpty();
        }
    }
}
