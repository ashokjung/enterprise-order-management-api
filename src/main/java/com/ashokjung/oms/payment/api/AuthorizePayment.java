package com.ashokjung.oms.payment.api;

import com.ashokjung.oms.shared.domain.Money;
import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import java.util.UUID;

/** The token comes from the payment provider's own form. Card numbers never reach this system. */
public record AuthorizePayment(UUID orderId, Money amount, String paymentToken) implements IntegrationMessage {
}
