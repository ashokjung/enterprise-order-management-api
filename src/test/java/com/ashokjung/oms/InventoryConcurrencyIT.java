package com.ashokjung.oms;

import static org.assertj.core.api.Assertions.assertThat;

import com.ashokjung.oms.inventory.api.ReserveStock;
import com.ashokjung.oms.inventory.api.StockLine;
import com.ashokjung.oms.inventory.application.InventoryService;
import com.ashokjung.oms.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Many buyers, few units, real database. */
class InventoryConcurrencyIT extends IntegrationTest {

    @Autowired
    private InventoryService inventory;

    @Test
    void sellsTheLastUnitOnce() throws Exception {
        String sku = sell(1);
        assertThat(reserveAtOnce(50, List.of(new StockLine(sku, 1)))).isEqualTo(1);
        assertThat(jdbc.queryForObject("select on_hand - reserved from stock_item where sku = ?", Integer.class, sku)).isZero();
    }

    @Test
    void doesNotDeadlockWhenOrdersListItemsInDifferentOrder() throws Exception {
        String a = sell(20);
        String b = sell(20);
        List<StockLine> forwards = List.of(new StockLine(a, 1), new StockLine(b, 1));
        List<StockLine> backwards = List.of(new StockLine(b, 1), new StockLine(a, 1));
        assertThat(reserveAtOnce(60, forwards, backwards)).isEqualTo(20);
    }

    /** Returns the number of successful reservations. */
    @SafeVarargs
    private long reserveAtOnce(int buyers, List<StockLine>... variants) throws Exception {
        List<UUID> orders = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(buyers)) {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<?>> running = new ArrayList<>();
            for (int i = 0; i < buyers; i++) {
                UUID order = UUID.randomUUID();
                orders.add(order);
                List<StockLine> lines = variants[i % variants.length];
                running.add(pool.submit(() -> {
                    start.await();
                    inventory.reserve(new ReserveStock(order, lines));
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> task : running) {
                task.get();
            }
        }
        long reserved = 0;
        for (UUID order : orders) {
            Integer rows = jdbc.queryForObject("select count(*) from stock_reservation where order_id = ?", Integer.class, order);
            reserved += rows != null && rows > 0 ? 1 : 0;
        }
        return reserved;
    }
}
