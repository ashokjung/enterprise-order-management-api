package com.ashokjung.oms.payment.api;

import com.ashokjung.oms.shared.domain.Money;
import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import java.util.UUID;

public record RefundPayment(UUID returnId, UUID orderId, Money amount) implements IntegrationMessage {
}
