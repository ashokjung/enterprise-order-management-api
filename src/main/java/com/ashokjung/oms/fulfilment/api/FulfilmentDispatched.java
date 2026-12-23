package com.ashokjung.oms.fulfilment.api;

import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import java.util.UUID;

public record FulfilmentDispatched(UUID orderId, String carrier, String trackingNumber) implements IntegrationMessage {
}
