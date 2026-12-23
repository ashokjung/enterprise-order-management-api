package com.ashokjung.oms.inventory.api;

import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import java.util.UUID;

public record StockReserved(UUID orderId) implements IntegrationMessage {
}
