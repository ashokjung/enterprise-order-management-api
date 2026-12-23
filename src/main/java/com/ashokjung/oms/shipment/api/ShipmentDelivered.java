package com.ashokjung.oms.shipment.api;

import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import java.time.Instant;
import java.util.UUID;

public record ShipmentDelivered(UUID orderId, Instant deliveredAt) implements IntegrationMessage {
}
