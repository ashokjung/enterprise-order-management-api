package com.ashokjung.oms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.ashokjung.oms.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

/** Local mode: the same API without tokens. */
@TestPropertySource(properties = "oms.auth-enabled=false")
class WithoutLoginIT extends IntegrationTest {

    @Test
    void oneCallerCanUseTheWholeApi() throws Exception {
        call(post("/api/v1/products"), null, Map.of("sku", "OPEN-1", "name", "Mug", "description", ""), 201);
        call(put("/api/v1/prices/OPEN-1"), null, Map.of("amount", "10.00", "currency", "EUR"), 200);
        call(post("/api/v1/inventory/OPEN-1/adjustments"), null, Map.of("delta", 5), 200);
        call(post("/api/v1/customers"), null, Map.of("name", "Local", "email", "local@example.com"), 201);
        String id = call(post("/api/v1/orders").header("Idempotency-Key", "without-login-1"), null,
                Map.of("currency", "EUR", "items", List.of(Map.of("sku", "OPEN-1", "quantity", 1)), "paymentToken", "tok_visa"), 201)
                .get("id").asString();
        eventually(() -> "CONFIRMED".equals(call(get("/api/v1/orders/" + id), null, null, 200).get("status").asString()));
    }

    @Test
    void keepsOtherPathsClosed() throws Exception {
        assertThat(call(get("/actuator/env"), null, null, 404).get("code").asString()).isEqualTo("not-found");
    }

    @Test
    void documentsAnApiWithoutTokens() throws Exception {
        JsonNode docs = call(get("/v3/api-docs"), null, null, 200);
        assertThat(docs.get("info").get("title").asString()).isEqualTo("Enterprise Order Management API");
        assertThat(docs.has("security")).isFalse();
    }
}
