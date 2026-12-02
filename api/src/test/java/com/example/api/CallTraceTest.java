package com.example.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 요청 하나가 filter → interceptor → controller → usecase → tx → service → adapter → sql 까지
 * 같은 transaction id(traceId)로 이어지는지 실제 로그 출력으로 검증한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureObservability(metrics = false)
@ExtendWith(OutputCaptureExtension.class)
class CallTraceTest {

    /** W3C traceparent: 다른 서비스가 넘긴 trace 를 이어받는지 본다. */
    private static final String INCOMING_TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";
    private static final String TRACEPARENT = "00-" + INCOMING_TRACE_ID + "-00f067aa0ba902b7-01";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private long create(String url, Object body) throws Exception {
        MvcResult result = mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private static List<String> linesOf(CapturedOutput output, String traceId) {
        return output.getAll().lines().filter(line -> line.contains(traceId)).toList();
    }

    @Test
    @DisplayName("주문 한 건의 모든 계층 로그가 이어받은 traceId 하나로 묶이고, 응답 헤더로 돌아온다")
    void orderIsTracedAcrossAllLayers(CapturedOutput output) throws Exception {
        long memberId = create("/api/members", Map.of("email", "trace-" + UUID.randomUUID() + "@example.com",
                "password", "tracePassword1", "name", "추적"));
        long productId = create("/api/products", Map.of("name", "추적 상품", "price", 1000, "stock", 5));

        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .header("traceparent", TRACEPARENT)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "memberId", memberId,
                                "items", List.of(Map.of("productId", productId, "quantity", 1))))))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Transaction-Id", INCOMING_TRACE_ID));

        String trace = String.join("\n", linesOf(output, INCOMING_TRACE_ID));
        assertThat(trace)
                .contains("→ [filter] POST /api/orders")
                .contains("→ [interceptor] pattern=/api/orders handler=OrderController.place")
                .contains("→ [controller] OrderController.place")
                .contains("→ [usecase] PlaceOrderUseCaseImpl.place")
                .contains("┌ [tx] begin PlaceOrderUseCaseImpl.place")
                .contains("→ [service] MemberService.ensureExists")
                .contains("→ [service] ProductService.decreaseStock(productId=" + productId + ", quantity=1)")
                .contains("→ [adapter] ProductPersistenceAdapter.findById(id=" + productId + ") port=ProductRepositoryPort")
                .contains("· [sql]")
                .contains("insert into orders")
                .contains("└ [tx] commit PlaceOrderUseCaseImpl.place")
                .contains("← [filter] POST /api/orders status=201");
        // 다른 요청의 로그가 섞이지 않는다
        assertThat(trace).doesNotContain("POST /api/products");
    }

    @Test
    @DisplayName("실패한 요청은 에러 본문에도 traceId 가 있고, 롤백이 같은 trace 에 남는다")
    void failureCarriesTraceId(CapturedOutput output) throws Exception {
        long memberId = create("/api/members", Map.of("email", "trace-" + UUID.randomUUID() + "@example.com",
                "password", "tracePassword1", "name", "추적"));
        long productId = create("/api/products", Map.of("name", "재고 1", "price", 1000, "stock", 1));

        MvcResult result = mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "memberId", memberId,
                                "items", List.of(Map.of("productId", productId, "quantity", 2))))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andReturn();

        String traceId = result.getResponse().getHeader("X-Transaction-Id");
        assertThat(objectMapper.readTree(result.getResponse().getContentAsString()).get("traceId").asText())
                .isEqualTo(traceId);
        assertThat(String.join("\n", linesOf(output, traceId)))
                .contains("✕ [service] ProductService.decreaseStock")
                .contains("error=InsufficientStockException")
                .contains("└ [tx] rollback PlaceOrderUseCaseImpl.place")
                .contains("← [filter] POST /api/orders status=409");
    }

    @Test
    @DisplayName("비밀번호 원문과 해시는 어떤 로그에도 남지 않는다")
    void passwordsAreNeverLogged(CapturedOutput output) throws Exception {
        create("/api/members", Map.of("email", "trace-" + UUID.randomUUID() + "@example.com",
                "password", "neverLogMe123", "name", "추적"));

        assertThat(output.getAll())
                .doesNotContain("neverLogMe123")
                .doesNotContainPattern("\\$2[abxy]?\\$\\d{2}\\$")
                .contains("encode(rawPassword=****)");
    }
}
