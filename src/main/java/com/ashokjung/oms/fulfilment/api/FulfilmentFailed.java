package com.ashokjung.oms.fulfilment.api;

import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import java.util.UUID;

public record FulfilmentFailed(UUID orderId, String reason) implements IntegrationMessage {
}
