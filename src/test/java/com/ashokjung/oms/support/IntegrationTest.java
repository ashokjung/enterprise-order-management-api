package com.ashokjung.oms.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.ashokjung.oms.order.domain.OrderStatus;
import com.ashokjung.oms.shared.application.Role;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Starts the real application against PostgreSQL, RabbitMQ and Redis in containers that all integration tests share. */
@SpringBootTest(properties = {
    "oms.payment-gateway=simulated",
    "oms.outbox-interval=50ms",
    "oms.timeout-check-interval=1h",
    "oms.retry-delay=200ms",
    "oms.max-attempts=3",
    "oms.rate-limit-per-minute=100000",
    "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:1/not-used"})
@AutoConfigureMockMvc
public abstract class IntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");
    @ServiceConnection
    static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:4-management-alpine");
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:8-alpine").withExposedPorts(6379);

    static {
        Stream.of(POSTGRES, RABBIT, REDIS).parallel().forEach(GenericContainer::start);
    }

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected JsonMapper json;
    @Autowired
    protected JdbcTemplate jdbc;

    protected static RequestPostProcessor as(String subject, Role... roles) {
        return jwt().jwt(token -> token.subject(subject))
                .authorities(Arrays.stream(roles).map(r -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r)).toList());
    }

    protected static RequestPostProcessor admin() {
        return as("admin", Role.ADMIN);
    }

    protected JsonNode call(MockHttpServletRequestBuilder request, RequestPostProcessor who, Object body, int expectedStatus) throws Exception {
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body instanceof String text ? text : json.writeValueAsString(body));
        }
        if (who != null) {
            request.with(who);
        }
        MvcResult result = mvc.perform(request).andReturn();
        String content = result.getResponse().getContentAsString();
        assertThat(result.getResponse().getStatus()).as(content).isEqualTo(expectedStatus);
        return content.isEmpty() ? null : json.readTree(content);
    }

    /** A new product with a price and stock; the unique SKU keeps tests independent of each other. */
    protected String sell(int stock) throws Exception {
        String sku = "IT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        call(post("/api/v1/products"), admin(), Map.of("sku", sku, "name", "Mug", "description", ""), 201);
        call(put("/api/v1/prices/" + sku), admin(), Map.of("amount", "10.00", "currency", "EUR"), 200);
        call(post("/api/v1/inventory/" + sku + "/adjustments"), admin(), Map.of("delta", stock), 200);
        return sku;
    }

    protected RequestPostProcessor newCustomer() throws Exception {
        RequestPostProcessor customer = as("customer-" + UUID.randomUUID(), Role.CUSTOMER);
        call(post("/api/v1/customers"), customer, Map.of("name", "Test", "email", "test@example.com"), 201);
        return customer;
    }

    protected String placeOrder(RequestPostProcessor customer, String sku, int quantity, String token) throws Exception {
        return call(post("/api/v1/orders").header("Idempotency-Key", UUID.randomUUID().toString()), customer,
                Map.of("currency", "EUR", "items", List.of(Map.of("sku", sku, "quantity", quantity)), "paymentToken", token), 201)
                .get("id").asString();
    }

    protected static void eventually(Callable<Boolean> condition) throws Exception {
        Instant deadline = Instant.now().plusSeconds(30);
        while (!Boolean.TRUE.equals(condition.call())) {
            if (Instant.now().isAfter(deadline)) {
                throw new AssertionError("Condition was not met within 30 seconds");
            }
            TimeUnit.MILLISECONDS.sleep(50);
        }
    }

    protected void awaitOrder(String id, OrderStatus status) throws Exception {
        eventually(() -> status.name().equals(call(get("/api/v1/orders/" + id), admin(), null, 200).get("status").asString()));
    }
}
