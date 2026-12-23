package com.ashokjung.oms.order.application;

import com.ashokjung.oms.order.domain.OrderStatus;
import java.time.Instant;
import java.util.UUID;

/** Null fields do not filter. {@code customerId} is set by the service for customers, never taken from their request. */
public record OrderFilter(UUID customerId, OrderStatus status, Instant createdFrom, Instant createdTo) {

    public OrderFilter ownedBy(UUID owner) {
        return new OrderFilter(owner, status, createdFrom, createdTo);
    }
}
