package com.ashokjung.oms.inventory.api;

import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import java.util.List;
import java.util.UUID;

public record ReserveStock(UUID orderId, List<StockLine> lines) implements IntegrationMessage {
}
