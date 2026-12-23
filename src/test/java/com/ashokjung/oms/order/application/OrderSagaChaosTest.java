package com.ashokjung.oms.order.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.ashokjung.oms.inventory.domain.ReservationStatus;
import com.ashokjung.oms.inventory.domain.StockLevel;
import com.ashokjung.oms.order.domain.Order;
import com.ashokjung.oms.order.domain.OrderStatus;
import com.ashokjung.oms.payment.domain.Payment;
import com.ashokjung.oms.payment.domain.PaymentStatus;
import com.ashokjung.oms.shared.domain.ConflictException;
import com.ashokjung.oms.shared.domain.NotFoundException;
import com.ashokjung.oms.shipment.domain.TrackingStatus;
import com.ashokjung.oms.support.OmsWorld;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Delivers messages in random order, repeats them and lets consumers fail, while customers cancel and the warehouse works.
 * Whatever happens, no stock and no money may be left behind. The seed in the failure message reproduces a run exactly.
 */
class OrderSagaChaosTest {

    private static final int RUNS = 400;
    private static final int ORDERS = 6;
    private static final int INITIAL_STOCK = 8;

    @Test
    void neverStrandsStockOrMoney() {
        Set<OrderStatus> reached = EnumSet.noneOf(OrderStatus.class);
        for (int seed = 0; seed < RUNS; seed++) {
            try {
                run(new java.util.Random(seed), reached);
            } catch (RuntimeException | AssertionError e) {
                throw new AssertionError("Failed with seed " + seed, e);
            }
        }
        // Proves that the test really explored the different endings.
        assertThat(reached).contains(OrderStatus.DELIVERED, OrderStatus.CANCELLED, OrderStatus.REJECTED);
    }

    private static void run(java.util.Random random, Set<OrderStatus> reached) {
        OmsWorld world = new OmsWorld();
        world.sell("MUG", "10.00", INITIAL_STOCK);
        world.sell("PEN", "3.33", INITIAL_STOCK);
        List<Order> orders = new ArrayList<>();
        for (int i = 0; i < ORDERS; i++) {
            orders.add(world.order().item("MUG", 1 + random.nextInt(3)).item("PEN", 1 + random.nextInt(2))
                    .token(random.nextInt(5) == 0 ? "tok_declined" : "tok_visa").place());
        }
        for (int step = 0; step < 400; step++) {
            world.relay();
            if (!world.queue.isEmpty() && random.nextInt(10) < 8) {
                deliverOne(world, random);
            } else {
                act(world, random, orders.get(random.nextInt(ORDERS)).id());
            }
        }
        finish(world, random, orders);
        orders.forEach(o -> reached.add(world.statusOf(o)));
        check(world, orders);
    }

    private static void deliverOne(OmsWorld world, java.util.Random random) {
        OmsWorld.Delivery delivery = world.queue.remove(random.nextInt(world.queue.size()));
        try {
            world.handle(delivery);
            if (random.nextInt(4) == 0) {
                world.queue.add(delivery);
            }
        } catch (ConflictException | NotFoundException | IllegalStateException e) {
            // What the retry queue does: try again later.
            world.queue.add(delivery);
        }
    }

    private static void act(OmsWorld world, java.util.Random random, UUID order) {
        try {
            switch (random.nextInt(9)) {
                case 0 -> world.orders.cancel(OmsWorld.ALICE, order, "chaos");
                case 1 -> world.fulfilment.fail(OmsWorld.ADMIN, order, "chaos");
                case 2, 3, 4 -> world.fulfilment.pick(OmsWorld.ADMIN, order);
                case 5, 6 -> world.fulfilment.dispatch(OmsWorld.ADMIN, order, "DHL", "T");
                default -> world.shipments.track(OmsWorld.ADMIN, order, TrackingStatus.DELIVERED, "Door");
            }
        } catch (ConflictException | NotFoundException e) {
            // This step was not possible right now; the API would answer 409 or 404.
        }
    }

    private static void finish(OmsWorld world, java.util.Random random, List<Order> orders) {
        for (int round = 0; round < 20; round++) {
            world.relay();
            for (int i = 0; i < 2_000 && !world.queue.isEmpty(); i++) {
                deliverOne(world, random);
                world.relay();
            }
            orders.forEach(o -> {
                try {
                    world.fulfilment.pick(OmsWorld.ADMIN, o.id());
                } catch (ConflictException | NotFoundException e) {
                    // already past this step
                }
                try {
                    world.fulfilment.dispatch(OmsWorld.ADMIN, o.id(), "DHL", "T");
                } catch (ConflictException | NotFoundException e) {
                    // already past this step
                }
                try {
                    world.shipments.track(OmsWorld.ADMIN, o.id(), TrackingStatus.DELIVERED, "Door");
                } catch (ConflictException | NotFoundException e) {
                    // already past this step
                }
            });
        }
        assertThat(world.queue).isEmpty();
    }

    private static void check(OmsWorld world, List<Order> orders) {
        Map<String, Integer> sold = new HashMap<>();
        for (Order placed : orders) {
            Order order = world.read(placed);
            assertThat(order.status()).isIn(OrderStatus.DELIVERED, OrderStatus.CANCELLED, OrderStatus.REJECTED);
            Optional<Payment> payment = world.allPayments().stream().filter(p -> p.orderId().equals(order.id())).findFirst();
            if (order.status() == OrderStatus.DELIVERED) {
                order.lines().forEach(l -> sold.merge(l.sku(), l.quantity(), Integer::sum));
                assertThat(payment.orElseThrow().status()).isEqualTo(PaymentStatus.CAPTURED);
                assertThat(world.gateway.captured.get(payment.get().id())).isEqualTo(order.amounts().total());
            } else {
                payment.ifPresent(p -> assertThat(world.gateway.captured).doesNotContainKey(p.id()));
            }
        }
        assertThat(world.gateway.authorized).isEmpty();
        assertThat(world.allReservations()).noneMatch(r -> r.status() == ReservationStatus.RESERVED);
        for (String sku : List.of("MUG", "PEN")) {
            assertThat(world.stock(sku)).isEqualTo(new StockLevel(sku, INITIAL_STOCK - sold.getOrDefault(sku, 0), 0));
        }
    }
}
