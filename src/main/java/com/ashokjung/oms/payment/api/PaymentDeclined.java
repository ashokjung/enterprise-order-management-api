package com.ashokjung.oms.payment.api;

import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import java.util.UUID;

public record PaymentDeclined(UUID orderId, String reason) implements IntegrationMessage {
}
