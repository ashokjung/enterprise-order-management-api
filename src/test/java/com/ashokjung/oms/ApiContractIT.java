package com.ashokjung.oms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.ashokjung.oms.shared.application.Role;
import com.ashokjung.oms.support.IntegrationTest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;

/** Status codes, error format, paging and access rules as clients see them. */
class ApiContractIT extends IntegrationTest {

    @Test
    void asksForAToken() throws Exception {
        JsonNode problem = call(get("/api/v1/orders"), null, null, 401);
        assertThat(problem.get("code").asString()).isEqualTo("unauthenticated");
        call(get("/actuator/env"), admin(), null, 403);
        call(get("/actuator/health/readiness"), null, null, 200);
    }

    @Test
    void servesSwaggerWithoutAToken() throws Exception {
        JsonNode docs = call(get("/v3/api-docs"), null, null, 200);
        assertThat(docs.get("paths").has("/api/v1/orders/{orderId}/tracking")).isTrue();
        assertThat(docs.get("security").get(0).has("bearer")).isTrue();
        for (String home : List.of("/", "/swagger", "/swagger-ui", "/swagger-ui/")) {
            assertThat(mvc.perform(get(home)).andReturn().getResponse().getRedirectedUrl()).as(home).isEqualTo("/swagger-ui.html");
        }
        assertThat(mvc.perform(get("/v3/api-docs.yaml")).andReturn().getResponse().getStatus()).isEqualTo(200);
        assertThat(mvc.perform(get("/swagger-ui.html")).andReturn().getResponse().getRedirectedUrl()).endsWith("/swagger-ui/index.html");
        assertThat(mvc.perform(get("/swagger-ui/index.html")).andReturn().getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void hidesOrdersOfOtherCustomers() throws Exception {
        RequestPostProcessor owner = newCustomer();
        RequestPostProcessor other = newCustomer();
        String order = placeOrder(owner, sell(5), 1, "tok_visa");
        assertThat(call(get("/api/v1/orders/" + order), other, null, 404).get("code").asString()).isEqualTo("not-found");
        call(post("/api/v1/orders/" + order + "/cancel"), other, Map.of("reason", "not mine"), 404);
        call(get("/api/v1/orders/" + order + "/tracking"), other, null, 404);
        String ownerId = call(get("/api/v1/orders/" + order), owner, null, 200).get("customerId").asString();
        assertThat(call(get("/api/v1/orders?customerId=" + ownerId), other, null, 200).get("totalItems").asInt()).isZero();
        assertThat(call(get("/api/v1/orders?customerId=" + ownerId + "&sort=total&size=5"), owner, null, 200).get("totalItems").asInt()).isEqualTo(1);
    }

    @Test
    void checksRoles() throws Exception {
        RequestPostProcessor customer = as("someone", Role.CUSTOMER);
        call(post("/api/v1/products"), customer, Map.of("sku", "HACK", "name", "x", "description", ""), 403);
        call(get("/api/v1/inventory/ANY"), customer, null, 403);
        call(get("/api/v1/payments/by-order/" + UUID.randomUUID()), as("stock", Role.INVENTORY_MANAGER), null, 403);
        call(put("/api/v1/prices/" + sell(1)), as("finance", Role.FINANCE_ADMIN), Map.of("amount", "5.00", "currency", "EUR"), 200);
    }

    @Test
    void describesInvalidRequests() throws Exception {
        RequestPostProcessor customer = newCustomer();
        MockHttpServletRequestBuilder bad = post("/api/v1/orders").header("Idempotency-Key", "bad-request-1").header("X-Correlation-Id", "trace-12345");
        JsonNode problem = call(bad, customer, Map.of("currency", "EUR", "paymentToken", "4111111111111111"), 400);
        assertThat(problem.get("code").asString()).isEqualTo("validation-failed");
        assertThat(problem.get("correlationId").asString()).isEqualTo("trace-12345");
        assertThat(problem.get("errors").get(0).get("field").asString()).isEqualTo("paymentToken");
        call(post("/api/v1/orders"), customer, Map.of("currency", "EUR", "paymentToken", "tok_visa"), 400);
        assertThat(call(post("/api/v1/orders").header("Idempotency-Key", "bad-request-2"), customer, "{", 400).get("code").asString())
                .isEqualTo("invalid-request");
        call(get("/api/v1/orders?sort=paymentToken"), customer, null, 422);
        call(get("/api/v1/orders?page=99999999&size=100"), customer, null, 422);
        call(get("/api/v1/products?page=99999999&size=100"), customer, null, 422);
        assertThat(call(put("/api/v1/prices/ANY"), admin(), Map.of("amount", "5.00", "currency", "ABC"), 422).get("code").asString())
                .isEqualTo("invalid-currency");
    }

    @Test
    void createsOneOrderForSimultaneousIdenticalRequests() throws Exception {
        String sku = sell(5);
        RequestPostProcessor customer = newCustomer();
        Map<String, Object> body = Map.of("currency", "EUR", "items", List.of(Map.of("sku", sku, "quantity", 1)), "paymentToken", "tok_visa");
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            List<Future<String>> results = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                results.add(pool.submit(() -> call(post("/api/v1/orders").header("Idempotency-Key", "same-key-1"), customer, body, 201)
                        .get("id").asString()));
            }
            Set<String> ids = new HashSet<>();
            for (Future<String> result : results) {
                ids.add(result.get());
            }
            assertThat(ids).hasSize(1);
        }
        call(post("/api/v1/orders").header("Idempotency-Key", "same-key-1"), customer,
                Map.of("currency", "EUR", "items", List.of(Map.of("sku", sku, "quantity", 2)), "paymentToken", "tok_visa"), 422);
    }
}
