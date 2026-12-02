package com.example.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 회원가입 → 상품 등록 → 쿠폰 발행 → 쿠폰 지급 → 주문 → 결제 전 구간을 HTTP 로 검증한다.
 *
 * <p>테스트끼리 같은 인메모리 DB 를 쓰므로, 매번 새 회원·상품·쿠폰을 만들어 서로 간섭하지 않게 한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CommerceScenarioTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    // ------------------------------------------------------------------ helpers

    private JsonNode call(org.springframework.test.web.servlet.RequestBuilder request, ResultMatcher expected)
            throws Exception {
        String body = mockMvc.perform(request).andExpect(expected).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private JsonNode postJson(String url, Object body, ResultMatcher expected) throws Exception {
        return call(post(url).contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)),
                expected);
    }

    private JsonNode getJson(String url) throws Exception {
        return call(get(url), status().isOk());
    }

    private long signUp() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        return postJson("/api/members", Map.of("email", email, "password", "password123", "name", "구매자"),
                status().isCreated()).get("id").asLong();
    }

    private long registerProduct(long price, int stock) throws Exception {
        return postJson("/api/products", Map.of("name", "상품-" + UUID.randomUUID().toString().substring(0, 8),
                "price", price, "stock", stock), status().isCreated()).get("id").asLong();
    }

    /** 정률 10%, 최대 5,000원, 최소 주문 10,000원 쿠폰. */
    private long createCoupon(int quantity) throws Exception {
        Instant now = Instant.now();
        return postJson("/api/coupons", Map.of(
                "name", "10% 할인",
                "discountType", "RATE",
                "discountValue", 10,
                "maxDiscountAmount", 5000,
                "minOrderAmount", 10000,
                "totalQuantity", quantity,
                "validFrom", now.minus(1, ChronoUnit.DAYS).toString(),
                "validUntil", now.plus(30, ChronoUnit.DAYS).toString()
        ), status().isCreated()).get("id").asLong();
    }

    private long issueCoupon(long couponId, long memberId) throws Exception {
        return postJson("/api/coupons/" + couponId + "/issues", Map.of("memberId", memberId),
                status().isCreated()).get("id").asLong();
    }

    private Map<String, Object> orderBody(long memberId, Long issuedCouponId, List<Map<String, Object>> items) {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("memberId", memberId);
        body.put("items", items);
        body.put("issuedCouponId", issuedCouponId);
        return body;
    }

    private static Map<String, Object> item(long productId, int quantity) {
        return Map.of("productId", productId, "quantity", quantity);
    }

    // ------------------------------------------------------------------ scenarios

    @Test
    @DisplayName("회원가입 → 상품 등록 → 쿠폰 발행 → 지급 → 주문 → 결제")
    void happyPath() throws Exception {
        long memberId = signUp();
        long keyboard = registerProduct(50000, 10);
        long mouse = registerProduct(20000, 5);
        long couponId = createCoupon(100);
        long issuedCouponId = issueCoupon(couponId, memberId);

        // 주문: 50,000×2 + 20,000×1 = 120,000, 10% = 12,000 이지만 최대 5,000
        JsonNode order = postJson("/api/orders",
                orderBody(memberId, issuedCouponId, List.of(item(keyboard, 2), item(mouse, 1))),
                status().isCreated());
        long orderId = order.get("id").asLong();
        assertThat(order.get("totalAmount").asLong()).isEqualTo(120000);
        assertThat(order.get("discountAmount").asLong()).isEqualTo(5000);
        assertThat(order.get("paymentAmount").asLong()).isEqualTo(115000);
        assertThat(order.get("status").asText()).isEqualTo("PENDING_PAYMENT");

        // 주문 시점에 재고 차감, 쿠폰 사용
        assertThat(getJson("/api/products/" + keyboard).get("stock").asInt()).isEqualTo(8);
        assertThat(getJson("/api/products/" + mouse).get("stock").asInt()).isEqualTo(4);
        JsonNode coupons = getJson("/api/members/" + memberId + "/coupons");
        assertThat(coupons.get(0).get("status").asText()).isEqualTo("USED");
        assertThat(coupons.get(0).get("usedOrderId").asLong()).isEqualTo(orderId);
        assertThat(getJson("/api/coupons/" + couponId).get("issuedQuantity").asInt()).isEqualTo(1);

        // 결제
        JsonNode payment = postJson("/api/payments", Map.of("orderId", orderId, "method", "CARD"),
                status().isCreated());
        assertThat(payment.get("status").asText()).isEqualTo("APPROVED");
        assertThat(payment.get("amount").asLong()).isEqualTo(115000);
        assertThat(payment.get("pgTransactionId").asText()).startsWith("FAKE-");

        JsonNode paidOrder = getJson("/api/orders/" + orderId);
        assertThat(paidOrder.get("status").asText()).isEqualTo("PAID");
        assertThat(paidOrder.get("paidAt").isNull()).isFalse();

        // 이미 결제된 주문은 다시 결제할 수 없다
        postJson("/api/payments", Map.of("orderId", orderId, "method", "CARD"), status().isConflict());
    }

    @Test
    @DisplayName("PG 가 거절하면 결제는 FAILED, 주문은 결제 대기로 남는다")
    void paymentRejected() throws Exception {
        long memberId = signUp();
        long expensive = registerProduct(6_000_000, 1); // fake PG 한도(5,000,000원) 초과
        long orderId = postJson("/api/orders", orderBody(memberId, null, List.of(item(expensive, 1))),
                status().isCreated()).get("id").asLong();

        JsonNode payment = postJson("/api/payments", Map.of("orderId", orderId, "method", "CARD"),
                status().isCreated());

        assertThat(payment.get("status").asText()).isEqualTo("FAILED");
        assertThat(payment.get("failureReason").asText()).contains("한도 초과");
        assertThat(getJson("/api/orders/" + orderId).get("status").asText()).isEqualTo("PENDING_PAYMENT");
        assertThat(getJson("/api/payments/" + payment.get("id").asLong()).get("status").asText()).isEqualTo("FAILED");
    }

    @Test
    @DisplayName("결제 전 취소하면 재고와 쿠폰이 돌아오고, 취소된 주문은 결제할 수 없다")
    void cancelBeforePayment() throws Exception {
        long memberId = signUp();
        long productId = registerProduct(30000, 3);
        long issuedCouponId = issueCoupon(createCoupon(10), memberId);
        long orderId = postJson("/api/orders", orderBody(memberId, issuedCouponId, List.of(item(productId, 3))),
                status().isCreated()).get("id").asLong();
        assertThat(getJson("/api/products/" + productId).get("status").asText()).isEqualTo("SOLD_OUT");

        JsonNode cancelled = postJson("/api/orders/" + orderId + "/cancel", Map.of(), status().isOk());

        assertThat(cancelled.get("status").asText()).isEqualTo("CANCELLED");
        JsonNode product = getJson("/api/products/" + productId);
        assertThat(product.get("stock").asInt()).isEqualTo(3);
        assertThat(product.get("status").asText()).isEqualTo("ON_SALE");
        assertThat(getJson("/api/members/" + memberId + "/coupons").get(0).get("status").asText())
                .isEqualTo("ISSUED");
        postJson("/api/payments", Map.of("orderId", orderId, "method", "CARD"), status().isConflict());
    }

    @Test
    @DisplayName("주문 도중 실패하면(이미 쓴 쿠폰) 앞서 차감한 재고까지 롤백된다")
    void placeOrderRollsBackStock() throws Exception {
        long memberId = signUp();
        long productId = registerProduct(20000, 10);
        long issuedCouponId = issueCoupon(createCoupon(10), memberId);
        postJson("/api/orders", orderBody(memberId, issuedCouponId, List.of(item(productId, 1))),
                status().isCreated());
        assertThat(getJson("/api/products/" + productId).get("stock").asInt()).isEqualTo(9);

        // 같은 쿠폰으로 다시 주문: 재고 차감 → 쿠폰 검증에서 실패
        postJson("/api/orders", orderBody(memberId, issuedCouponId, List.of(item(productId, 4))),
                status().isConflict());

        assertThat(getJson("/api/products/" + productId).get("stock").asInt()).isEqualTo(9);
    }

    @Test
    @DisplayName("재고 부족, 남의 쿠폰, 최소 주문 금액 미달은 409")
    void orderConflicts() throws Exception {
        long memberId = signUp();
        long other = signUp();
        long productId = registerProduct(5000, 1);
        long othersCoupon = issueCoupon(createCoupon(10), other);
        long myCoupon = issueCoupon(createCoupon(10), memberId);

        postJson("/api/orders", orderBody(memberId, null, List.of(item(productId, 2))), status().isConflict());
        postJson("/api/orders", orderBody(memberId, othersCoupon, List.of(item(productId, 1))), status().isConflict());
        // 5,000원 주문 < 최소 주문 금액 10,000원
        postJson("/api/orders", orderBody(memberId, myCoupon, List.of(item(productId, 1))), status().isConflict());

        assertThat(getJson("/api/products/" + productId).get("stock").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("쿠폰 지급: 중복 지급과 수량 소진은 409, 없는 회원은 404")
    void issueConflicts() throws Exception {
        long couponId = createCoupon(1);
        long first = signUp();
        issueCoupon(couponId, first);

        postJson("/api/coupons/" + couponId + "/issues", Map.of("memberId", first), status().isConflict());
        postJson("/api/coupons/" + couponId + "/issues", Map.of("memberId", signUp()), status().isConflict());
        postJson("/api/coupons/" + createCoupon(1) + "/issues", Map.of("memberId", 987654321L),
                status().isNotFound());
    }

    @Test
    @DisplayName("회원가입: 같은 email 은 409, 응답에 비밀번호는 없다")
    void signUpRules() throws Exception {
        String email = "dup-" + UUID.randomUUID() + "@example.com";
        Map<String, String> body = Map.of("email", email, "password", "password123", "name", "구매자");

        JsonNode created = postJson("/api/members", body, status().isCreated());
        assertThat(created.has("password")).isFalse();

        postJson("/api/members", body, status().isConflict());
    }

    @Test
    @DisplayName("웹 입력 검증: 잘못된 enum 값과 빈 주문은 400")
    void webValidation() throws Exception {
        mockMvc.perform(post("/api/payments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":1,\"method\":\"BITCOIN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.method").exists());
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"memberId\":1,\"items\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.items").exists());
    }
}
