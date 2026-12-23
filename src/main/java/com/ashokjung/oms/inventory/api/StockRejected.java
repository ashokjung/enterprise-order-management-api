package com.ashokjung.oms.inventory.api;

import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import java.util.UUID;

public record StockRejected(UUID orderId, String sku) implements IntegrationMessage {
}
