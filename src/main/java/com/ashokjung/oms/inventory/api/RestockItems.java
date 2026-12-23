package com.ashokjung.oms.inventory.api;

import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import java.util.List;
import java.util.UUID;

public record RestockItems(UUID returnId, UUID orderId, List<StockLine> lines) implements IntegrationMessage {
}
