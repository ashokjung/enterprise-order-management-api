package com.ashokjung.oms.inventory.application;

import com.ashokjung.oms.inventory.api.ReserveStock;
import com.ashokjung.oms.inventory.api.RestockItems;
import com.ashokjung.oms.inventory.api.StockLine;
import com.ashokjung.oms.inventory.api.StockRejected;
import com.ashokjung.oms.inventory.api.StockReserved;
import com.ashokjung.oms.inventory.domain.Reservation;
import com.ashokjung.oms.inventory.domain.ReservationStatus;
import com.ashokjung.oms.inventory.domain.StockLevel;
import com.ashokjung.oms.shared.application.Actor;
import com.ashokjung.oms.shared.application.Role;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.NotFoundException;
import com.ashokjung.oms.shared.messaging.MessagePublisher;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

public class InventoryService {

    private final StockRepository stock;
    private final MessagePublisher publisher;
    private final TransactionRunner transactions;

    public InventoryService(StockRepository stock, MessagePublisher publisher, TransactionRunner transactions) {
        this.stock = stock;
        this.publisher = publisher;
        this.transactions = transactions;
    }

    public StockLevel get(Actor actor, String sku) {
        actor.requireAny(Role.INVENTORY_MANAGER, Role.ORDER_MANAGER, Role.ADMIN);
        return transactions.call(() -> stock.find(sku).orElseThrow(() -> new NotFoundException("Stock", sku)));
    }

    public StockLevel adjust(Actor actor, String sku, int delta) {
        actor.requireAny(Role.INVENTORY_MANAGER, Role.ADMIN);
        return transactions.call(() -> {
            if (!stock.adjust(sku, delta)) {
                throw new BusinessRuleException("invalid-stock", "The change would drop stock below the reserved quantity");
            }
            return stock.find(sku).orElseThrow(() -> new NotFoundException("Stock", sku));
        });
    }

    /** All lines or none. Lines are processed in SKU order so that two orders can never deadlock each other. */
    public void reserve(ReserveStock command) {
        transactions.run(() -> {
            UUID orderId = command.orderId();
            if (!stock.lockReservations(orderId).isEmpty()) {
                return;
            }
            List<StockLine> lines = command.lines().stream().sorted(Comparator.comparing(StockLine::sku)).toList();
            List<StockLine> done = new ArrayList<>();
            for (StockLine line : lines) {
                if (!stock.tryReserve(line.sku(), line.quantity())) {
                    done.forEach(d -> stock.unreserve(d.sku(), d.quantity()));
                    publisher.publish(new StockRejected(orderId, line.sku()));
                    return;
                }
                done.add(line);
            }
            lines.forEach(line -> stock.addReservation(
                    new Reservation(orderId, line.sku(), line.quantity(), ReservationStatus.RESERVED)));
            publisher.publish(new StockReserved(orderId));
        });
    }

    /** Safe to repeat, and a no-op when nothing was reserved. */
    public void release(UUID orderId) {
        settle(orderId, ReservationStatus.RELEASED, r -> stock.unreserve(r.sku(), r.quantity()));
    }

    public void commit(UUID orderId) {
        settle(orderId, ReservationStatus.COMMITTED, r -> stock.commitReserved(r.sku(), r.quantity()));
    }

    public void restock(RestockItems command) {
        transactions.run(() -> command.lines().stream()
                .sorted(Comparator.comparing(StockLine::sku))
                .forEach(line -> stock.adjust(line.sku(), line.quantity())));
    }

    private void settle(UUID orderId, ReservationStatus target, Consumer<Reservation> effect) {
        transactions.run(() -> {
            List<Reservation> open = stock.lockReservations(orderId).stream()
                    .filter(r -> r.status() == ReservationStatus.RESERVED).toList();
            if (!open.isEmpty()) {
                open.forEach(effect);
                stock.markReservations(orderId, target);
            }
        });
    }
}
