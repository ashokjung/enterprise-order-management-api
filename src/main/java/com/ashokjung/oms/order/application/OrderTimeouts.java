package com.ashokjung.oms.order.application;

import com.ashokjung.oms.order.domain.OrderStatus;
import com.ashokjung.oms.shared.application.TransactionRunner;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/** Reconciliation: finds orders whose workflow stopped and either cancels them or repeats the last command. */
public class OrderTimeouts {

    private static final int BATCH = 100;

    private final OrderRepository orders;
    private final OrderProcess process;
    private final TransactionRunner transactions;
    private final Clock clock;
    private final Duration workflowTimeout;
    private final Duration confirmationTimeout;

    public OrderTimeouts(OrderRepository orders, OrderProcess process, TransactionRunner transactions, Clock clock,
                         Duration workflowTimeout, Duration confirmationTimeout) {
        this.orders = orders;
        this.process = process;
        this.transactions = transactions;
        this.clock = clock;
        this.workflowTimeout = workflowTimeout;
        this.confirmationTimeout = confirmationTimeout;
    }

    /**
     * Returns the ids it cancelled; repeating a command is routine and not reported.
     * One transaction per order, so one bad order cannot block the others.
     */
    public List<UUID> sweep(BiConsumer<UUID, RuntimeException> onError) {
        List<UUID> cancelled = new ArrayList<>();
        cancelled.addAll(recover(EnumSet.of(OrderStatus.PENDING, OrderStatus.INVENTORY_RESERVED, OrderStatus.CONFIRMED,
                OrderStatus.CANCELLING), workflowTimeout, onError));
        cancelled.addAll(recover(EnumSet.of(OrderStatus.PAYMENT_AUTHORIZED), confirmationTimeout, onError));
        return cancelled;
    }

    private List<UUID> recover(Set<OrderStatus> statuses, Duration timeout, BiConsumer<UUID, RuntimeException> onError) {
        Instant before = clock.instant().minus(timeout);
        List<UUID> stale = transactions.call(() -> orders.findStale(statuses, before, BATCH));
        List<UUID> cancelled = new ArrayList<>();
        for (UUID id : stale) {
            try {
                boolean ended = transactions.call(() -> orders.findById(id)
                        .filter(order -> statuses.contains(order.status()) && order.updatedAt().isBefore(before))
                        .map(order -> {
                            process.recover(order);
                            orders.update(order);
                            return order.status() == OrderStatus.CANCELLED;
                        }).orElse(false));
                if (ended) {
                    cancelled.add(id);
                }
            } catch (RuntimeException e) {
                onError.accept(id, e);
            }
        }
        return cancelled;
    }
}
