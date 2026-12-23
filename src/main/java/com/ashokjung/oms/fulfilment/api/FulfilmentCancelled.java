package com.ashokjung.oms.fulfilment.api;

import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import java.util.UUID;

public record FulfilmentCancelled(UUID orderId) implements IntegrationMessage {
}
