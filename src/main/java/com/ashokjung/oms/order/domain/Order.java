package com.ashokjung.oms.order.domain;

import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.ConflictException;
import com.ashokjung.oms.shared.domain.Money;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Consistency boundary for one purchase: its lines, amounts and status change together. Stock, payment and warehouse work
 * are separate aggregates, reached only through messages, so no transaction ever has to lock all of them.
 */
public final class Order {

    private final UUID id;
    private final UUID customerId;
    private final List<OrderLine> lines;
    private final OrderAmounts amounts;
    private final String paymentToken;
    private final boolean autoConfirm;
    private final Instant createdAt;
    private final long version;
    private OrderStatus status;
    private String closeReason;
    private Instant updatedAt;
    private Instant deliveredAt;

    /** Rebuilds an order from storage. New orders go through {@link #place}. */
    public Order(UUID id, UUID customerId, List<OrderLine> lines, OrderAmounts amounts, String paymentToken, boolean autoConfirm,
                 OrderStatus status, String closeReason, Instant createdAt, Instant updatedAt, Instant deliveredAt, long version) {
        this.id = id;
        this.customerId = customerId;
        this.lines = List.copyOf(lines);
        this.amounts = amounts;
        this.paymentToken = paymentToken;
        this.autoConfirm = autoConfirm;
        this.status = status;
        this.closeReason = closeReason;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.deliveredAt = deliveredAt;
        this.version = version;
    }

    public static Order place(UUID id, UUID customerId, List<OrderLine> lines, OrderAmounts amounts, String paymentToken,
                              boolean autoConfirm, Instant now) {
        if (lines.isEmpty()) {
            throw new BusinessRuleException("no-items", "An order needs at least one line");
        }
        Money sum = lines.stream().map(OrderLine::total).reduce(Money.zero(amounts.subtotal().currency()), Money::plus);
        if (!sum.equals(amounts.subtotal())) {
            throw new BusinessRuleException("invalid-total", "The subtotal does not match the order lines");
        }
        if (!amounts.total().positive()) {
            throw new BusinessRuleException("invalid-total", "An order total must be more than zero");
        }
        return new Order(id, customerId, lines, amounts, paymentToken, autoConfirm, OrderStatus.PENDING, null, now, now, null, 0);
    }

    public void stockReserved(Instant now) {
        move(OrderStatus.INVENTORY_RESERVED, now);
    }

    public void paymentAuthorized(Instant now) {
        move(OrderStatus.PAYMENT_AUTHORIZED, now);
    }

    public void confirm(Instant now) {
        move(OrderStatus.CONFIRMED, now);
    }

    public void fulfilmentStarted(Instant now) {
        move(OrderStatus.FULFILLING, now);
    }

    public void shipped(Instant now) {
        move(OrderStatus.SHIPPED, now);
    }

    public void delivered(Instant at, Instant now) {
        move(OrderStatus.DELIVERED, now);
        deliveredAt = at;
    }

    public void reject(String reason, Instant now) {
        move(OrderStatus.REJECTED, now);
        closeReason = reason;
    }

    /** Ends the order at once. Only for cases where the warehouse is known not to be working on it. */
    public void close(String reason, Instant now) {
        move(OrderStatus.CANCELLED, now);
        if (closeReason == null) {
            closeReason = reason;
        }
    }

    /** Before confirmation the order ends at once; after it, the warehouse has to stop first. */
    public Cancellation cancel(String reason, Instant now) {
        return switch (status) {
            case PENDING, INVENTORY_RESERVED, PAYMENT_AUTHORIZED -> {
                close(reason, now);
                yield Cancellation.DONE;
            }
            case CONFIRMED, FULFILLING -> {
                move(OrderStatus.CANCELLING, now);
                closeReason = reason;
                yield Cancellation.WAITING_FOR_WAREHOUSE;
            }
            case CANCELLING, CANCELLED -> Cancellation.ALREADY_REQUESTED;
            case SHIPPED, DELIVERED, REJECTED -> throw new ConflictException("order-state",
                    "An order that is " + status + " cannot be cancelled" + (status == OrderStatus.REJECTED ? "" : "; request a return"));
        };
    }

    /** Restarts the timeout clock after a follow-up message was sent again. */
    public void touch(Instant now) {
        updatedAt = now;
    }

    private void move(OrderStatus target, Instant now) {
        if (!status.next().contains(target)) {
            throw new ConflictException("order-state", "Order cannot go from " + status + " to " + target);
        }
        status = target;
        updatedAt = now;
        if (target == OrderStatus.SHIPPED) {
            closeReason = null;
        }
    }

    public UUID id() {
        return id;
    }

    public UUID customerId() {
        return customerId;
    }

    public List<OrderLine> lines() {
        return lines;
    }

    public OrderAmounts amounts() {
        return amounts;
    }

    public String paymentToken() {
        return paymentToken;
    }

    public boolean autoConfirm() {
        return autoConfirm;
    }

    public OrderStatus status() {
        return status;
    }

    public String closeReason() {
        return closeReason;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public Instant deliveredAt() {
        return deliveredAt;
    }

    public long version() {
        return version;
    }
}
