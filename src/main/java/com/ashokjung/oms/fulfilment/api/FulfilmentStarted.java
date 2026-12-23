package com.ashokjung.oms.fulfilment.api;

import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import java.util.UUID;

public record FulfilmentStarted(UUID orderId) implements IntegrationMessage {
}
