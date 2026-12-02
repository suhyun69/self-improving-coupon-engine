package com.example.api.common.logging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 실행 중인 컨텍스트에서 읽은 호출 그래프가 코드의 주입 관계와 맞는지 본다. */
@SpringBootTest
@AutoConfigureMockMvc
class CallGraphControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("노드는 계층별 빈과 DB·외부 시스템, 간선은 주입 관계, 엔드포인트는 컨트롤러로 이어진다")
    void graph() throws Exception {
        JsonNode graph = objectMapper.readTree(mockMvc.perform(get(CallGraphController.PATH))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());

        Set<String> nodes = new HashSet<>();
        graph.get("nodes").forEach(n -> nodes.add(n.get("id").asText() + "|" + n.get("layer").asText()));
        assertThat(nodes).contains(
                "OrderController|controller", "PlaceOrderUseCaseImpl|usecase", "CouponService|service",
                "ProductPersistenceAdapter|adapter", "db|db", "ext:PG|external");
        assertThat(nodes).noneMatch(n -> n.startsWith("CallGraphController") || n.startsWith("ProductJpaRepository"));

        Set<String> edges = new HashSet<>();
        graph.get("edges").forEach(e -> edges.add(e.get("source").asText() + ">" + e.get("target").asText()));
        assertThat(edges).contains(
                "OrderController>PlaceOrderUseCaseImpl",
                "PlaceOrderUseCaseImpl>MemberService", "PlaceOrderUseCaseImpl>ProductService",
                "PlaceOrderUseCaseImpl>CouponService", "PlaceOrderUseCaseImpl>OrderService",
                "ProductService>ProductPersistenceAdapter", "ProductPersistenceAdapter>db",
                "PaymentService>FakePaymentGatewayAdapter", "FakePaymentGatewayAdapter>ext:PG",
                "MemberService>BCryptPasswordEncoderAdapter");
        assertThat(edges).doesNotContain("BCryptPasswordEncoderAdapter>db");

        Set<String> endpoints = new HashSet<>();
        graph.get("endpoints").forEach(e -> endpoints.add(
                e.get("method").asText() + " " + e.get("path").asText() + " " + e.get("handler").asText()));
        assertThat(endpoints).contains(
                "POST /api/orders OrderController.place",
                "POST /api/payments PaymentController.pay",
                "POST /api/coupons/{couponId}/issues CouponController.issue");

        JsonNode adapter = null;
        for (JsonNode n : graph.get("nodes")) {
            if (n.get("id").asText().equals("ProductPersistenceAdapter")) {
                adapter = n;
            }
        }
        assertThat(adapter).isNotNull();
        assertThat(adapter.get("port").asText()).isEqualTo("ProductRepositoryPort");
    }
}
