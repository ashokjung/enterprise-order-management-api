package com.ashokjung.oms.fulfilment.api;

import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import java.util.List;
import java.util.UUID;

public record StartFulfilment(UUID orderId, List<FulfilmentLine> lines) implements IntegrationMessage {
}
