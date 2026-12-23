package com.ashokjung.oms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.ashokjung.oms.order.domain.OrderStatus;
import com.ashokjung.oms.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;

/** The complete workflow over HTTP, PostgreSQL and RabbitMQ. */
class OrderWorkflowIT extends IntegrationTest {

    @Test
    void fromOrderToRefund() throws Exception {
        String sku = sell(5);
        RequestPostProcessor customer = newCustomer();
        String order = placeOrder(customer, sku, 2, "tok_visa");
        awaitOrder(order, OrderStatus.CONFIRMED);
        eventually(() -> mvc.perform(get("/api/v1/fulfilments/" + order).with(admin())).andReturn().getResponse().getStatus() == 200);

        call(post("/api/v1/fulfilments/" + order + "/pick"), admin(), null, 200);
        call(post("/api/v1/fulfilments/" + order + "/dispatch"), admin(), Map.of("carrier", "DHL", "trackingNumber", "T-1"), 200);
        awaitOrder(order, OrderStatus.SHIPPED);
        eventually(() -> mvc.perform(get("/api/v1/orders/" + order + "/tracking").with(customer)).andReturn().getResponse().getStatus() == 200);
        eventually(() -> call(get("/api/v1/inventory/" + sku), admin(), null, 200).get("onHand").asInt() == 3);
        call(post("/api/v1/shipments/" + order + "/events"), admin(), Map.of("status", "DELIVERED", "location", "Door"), 200);
        awaitOrder(order, OrderStatus.DELIVERED);

        String request = call(post("/api/v1/orders/" + order + "/return").header("Idempotency-Key", "return-key-1"), customer,
                Map.of("items", List.of(Map.of("sku", sku, "quantity", 1)), "reason", "too big"), 201).get("id").asString();
        call(post("/api/v1/returns/" + request + "/approve"), admin(), null, 200);
        call(post("/api/v1/returns/" + request + "/receive"), admin(), null, 200);
        eventually(() -> "REFUNDED".equals(call(get("/api/v1/returns/" + request), customer, null, 200).get("status").asString()));
        eventually(() -> call(get("/api/v1/inventory/" + sku), admin(), null, 200).get("onHand").asInt() == 4);
        JsonNode payment = call(get("/api/v1/payments/by-order/" + order), admin(), null, 200);
        assertThat(payment.get("status").asString()).isEqualTo("CAPTURED");
        assertThat(payment.get("refunded").get("amount").decimalValue()).isEqualByComparingTo("10.00");
    }

    @Test
    void compensatesADeclinedPayment() throws Exception {
        String sku = sell(5);
        String order = placeOrder(newCustomer(), sku, 2, "tok_declined");
        awaitOrder(order, OrderStatus.REJECTED);
        eventually(() -> call(get("/api/v1/inventory/" + sku), admin(), null, 200).get("available").asInt() == 5);
    }

    @Test
    void cancelsAConfirmedOrder() throws Exception {
        String sku = sell(5);
        RequestPostProcessor customer = newCustomer();
        String order = placeOrder(customer, sku, 2, "tok_visa");
        awaitOrder(order, OrderStatus.CONFIRMED);
        call(post("/api/v1/orders/" + order + "/cancel"), customer, Map.of("reason", "changed my mind"), 202);
        awaitOrder(order, OrderStatus.CANCELLED);
        eventually(() -> call(get("/api/v1/inventory/" + sku), admin(), null, 200).get("reserved").asInt() == 0);
        eventually(() -> "VOIDED".equals(call(get("/api/v1/payments/by-order/" + order), admin(), null, 200).get("status").asString()));
    }

    @Test
    void ordersTheCart() throws Exception {
        String sku = sell(5);
        RequestPostProcessor customer = newCustomer();
        call(put("/api/v1/cart/items/" + sku), customer, Map.of("quantity", 4), 200);
        call(put("/api/v1/cart/items/" + sku), customer, Map.of("quantity", 3), 200);
        assertThat(call(get("/api/v1/cart/quote"), customer, null, 200).get("total").get("amount").decimalValue()).isEqualByComparingTo("30.00");
        String order = call(post("/api/v1/orders").header("Idempotency-Key", "cart-order-1"), customer,
                Map.of("currency", "EUR", "paymentToken", "tok_visa"), 201).get("id").asString();
        awaitOrder(order, OrderStatus.CONFIRMED);
        assertThat(call(get("/api/v1/cart"), customer, null, 200).get("items").size()).isZero();
    }
}
