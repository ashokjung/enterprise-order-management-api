package com.ashokjung.oms.order.api;

import com.ashokjung.oms.shared.domain.Money;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Read-only view for other modules. {@code deliveredAt} is null until delivery. */
public record OrderSnapshot(UUID id, UUID customerId, List<OrderedLine> lines, Money subtotal, Money total, Instant deliveredAt) {
}
