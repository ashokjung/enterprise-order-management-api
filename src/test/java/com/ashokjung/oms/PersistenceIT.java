package com.ashokjung.oms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.ashokjung.oms.order.application.OrderRepository;
import com.ashokjung.oms.order.application.OrderTimeouts;
import com.ashokjung.oms.order.domain.Order;
import com.ashokjung.oms.order.domain.OrderStatus;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.support.IntegrationTest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

class PersistenceIT extends IntegrationTest {

    @Autowired
    private OrderRepository orders;
    @Autowired
    private TransactionRunner transactions;
    @Autowired
    private OrderTimeouts timeouts;

    @Test
    void refusesAStaleWrite() throws Exception {
        String id = placeOrder(newCustomer(), sell(5), 1, "tok_visa");
        awaitOrder(id, OrderStatus.CONFIRMED);
        Order first = transactions.call(() -> orders.findById(UUID.fromString(id)).orElseThrow());
        Order second = transactions.call(() -> orders.findById(UUID.fromString(id)).orElseThrow());
        first.cancel("first", Instant.now());
        transactions.run(() -> orders.update(first));
        second.cancel("second", Instant.now());
        assertThatThrownBy(() -> transactions.run(() -> orders.update(second))).isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void theDatabaseItselfRefusesToOversell() throws Exception {
        String sku = sell(1);
        assertThatThrownBy(() -> jdbc.update("update stock_item set reserved = 2 where sku = ?", sku))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("stock_never_oversold");
    }

    @Test
    void cancelsAnOrderThatWasNeverConfirmed() throws Exception {
        String sku = sell(5);
        String id = call(post("/api/v1/orders").header("Idempotency-Key", UUID.randomUUID().toString()), newCustomer(),
                Map.of("currency", "EUR", "items", List.of(Map.of("sku", sku, "quantity", 1)), "paymentToken", "tok_visa", "autoConfirm", false), 201)
                .get("id").asString();
        awaitOrder(id, OrderStatus.PAYMENT_AUTHORIZED);
        jdbc.update("update customer_order set updated_at = now() - interval '1 hour' where id = ?", UUID.fromString(id));
        assertThat(timeouts.sweep((order, e) -> { })).contains(UUID.fromString(id));
        awaitOrder(id, OrderStatus.CANCELLED);
        eventually(() -> call(get("/api/v1/inventory/" + sku), admin(), null, 200).get("reserved").asInt() == 0);
    }
}
