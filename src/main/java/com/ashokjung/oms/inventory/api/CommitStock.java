package com.ashokjung.oms.inventory.api;

import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import java.util.UUID;

/** The goods left the warehouse: turn the reservation into a stock reduction. */
public record CommitStock(UUID orderId) implements IntegrationMessage {
}
