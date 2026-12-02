package com.example.api.common.web;

import com.example.api.common.logging.ErrorSignals;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 공통 예외 처리 검증.
 *
 * <p>도메인 예외가 공통 타입을 통해 HTTP로 번역되는지, 그리고 프레임워크가 던지는
 * 요청 오류들이 일관된 본문으로 돌아오는지를 본다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MeterRegistry meterRegistry;

    private double errorCount(String category, String code, String uri) {
        Counter counter = meterRegistry.find(ErrorSignals.METRIC)
                .tags("category", category, "code", code, "uri", uri).counter();
        return counter == null ? 0 : counter.count();
    }

    @Test
    @DisplayName("도메인의 NotFound 계열 예외는 404로 번역된다")
    void notFoundIsTranslated() throws Exception {
        mockMvc.perform(get("/api/products/987654321"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    @DisplayName("깨진 JSON 본문은 500이 아니라 400으로 돌아온다")
    void malformedJsonIsBadRequest() throws Exception {
        mockMvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.code").value("MALFORMED_BODY"))
                .andExpect(jsonPath("$.message").value("요청 본문을 읽을 수 없습니다."));
    }

    @Test
    @DisplayName("경로 변수 타입이 맞지 않으면 400으로 돌아온다")
    void typeMismatchIsBadRequest() throws Exception {
        mockMvc.perform(get("/api/products/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("TYPE_MISMATCH"))
                .andExpect(jsonPath("$.message").value("'id' 값이 올바르지 않습니다."));
    }

    @Test
    @DisplayName("검증 실패 응답에는 fieldErrors가 포함된다")
    void validationFailureCarriesFieldErrors() throws Exception {
        mockMvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"price\":1000,\"stock\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.name").exists());
    }

    @Test
    @DisplayName("정상 응답에는 fieldErrors가 직렬화되지 않는다")
    void errorResponseOmitsNullFields() throws Exception {
        mockMvc.perform(get("/api/products/987654321"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.fieldErrors").doesNotExist());
    }

    @Test
    @DisplayName("오류는 분류(category)·코드·경로 패턴 라벨로 app.errors 메트릭에 남는다")
    void errorIsCountedWithClassification() throws Exception {
        double before = errorCount("CLIENT", "PRODUCT_NOT_FOUND", "/api/products/{id}");

        mockMvc.perform(get("/api/products/987654321")).andExpect(status().isNotFound());

        assertThat(errorCount("CLIENT", "PRODUCT_NOT_FOUND", "/api/products/{id}")).isEqualTo(before + 1);
    }

    @Test
    @DisplayName("업무 규칙 위반은 BUSINESS 로 분류되고 응답 코드에 원인이 담긴다")
    void businessRejectionIsClassified() throws Exception {
        String member = mockMvc.perform(post("/api/members").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"stock-" + System.nanoTime() + "@example.com\","
                                + "\"password\":\"password123\",\"name\":\"buyer\"}"))
                .andReturn().getResponse().getContentAsString();
        String product = mockMvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"one\",\"price\":1000,\"stock\":1}"))
                .andReturn().getResponse().getContentAsString();
        long memberId = Long.parseLong(member.replaceAll(".*\"id\":(\\d+).*", "$1"));
        long productId = Long.parseLong(product.replaceAll(".*\"id\":(\\d+).*", "$1"));
        double before = errorCount("BUSINESS", "INSUFFICIENT_STOCK", "/api/orders");

        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"memberId\":" + memberId + ",\"items\":[{\"productId\":" + productId
                                + ",\"quantity\":2}]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));

        assertThat(errorCount("BUSINESS", "INSUFFICIENT_STOCK", "/api/orders")).isEqualTo(before + 1);
    }
}
