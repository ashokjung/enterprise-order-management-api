package com.ashokjung.oms.payment.api;

import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import java.util.UUID;

public record PaymentAuthorized(UUID orderId) implements IntegrationMessage {
}
