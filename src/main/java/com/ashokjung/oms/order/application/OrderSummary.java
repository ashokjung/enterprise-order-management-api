package com.ashokjung.oms.order.application;

import com.ashokjung.oms.order.domain.OrderStatus;
import com.ashokjung.oms.shared.domain.Money;
import java.time.Instant;
import java.util.UUID;

/** List row. Loaded with one query and without order lines, so a page of orders never causes N+1 queries. */
public record OrderSummary(UUID id, UUID customerId, OrderStatus status, Money total, Instant createdAt) {
}
