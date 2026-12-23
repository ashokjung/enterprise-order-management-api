package com.ashokjung.oms.order.domain;

import java.util.EnumSet;
import java.util.Set;

/** Order state machine. {@code next()} is the only place where legal transitions are defined. */
public enum OrderStatus {
    PENDING, INVENTORY_RESERVED, PAYMENT_AUTHORIZED, CONFIRMED, FULFILLING, SHIPPED, DELIVERED, CANCELLING, CANCELLED, REJECTED;

    public Set<OrderStatus> next() {
        return switch (this) {
            case PENDING -> EnumSet.of(INVENTORY_RESERVED, REJECTED, CANCELLED);
            case INVENTORY_RESERVED -> EnumSet.of(PAYMENT_AUTHORIZED, REJECTED, CANCELLED);
            case PAYMENT_AUTHORIZED -> EnumSet.of(CONFIRMED, CANCELLED);
            // SHIPPED directly from CONFIRMED: the "started" event may arrive after the "dispatched" event.
            case CONFIRMED -> EnumSet.of(FULFILLING, SHIPPED, CANCELLING, CANCELLED);
            case FULFILLING -> EnumSet.of(SHIPPED, CANCELLING, CANCELLED);
            // SHIPPED: the parcel left before the cancellation reached the warehouse.
            case CANCELLING -> EnumSet.of(CANCELLED, SHIPPED);
            case SHIPPED -> EnumSet.of(DELIVERED);
            case DELIVERED, CANCELLED, REJECTED -> EnumSet.noneOf(OrderStatus.class);
        };
    }

    /** Ended without a sale: any stock or money still held for it must be given back. */
    public boolean dead() {
        return this == CANCELLED || this == REJECTED;
    }
}
