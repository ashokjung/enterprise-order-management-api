package com.ashokjung.oms.shared.messaging;

import java.util.UUID;

/** Marker for every command and event that crosses a module boundary through the broker. */
public interface IntegrationMessage {

    /** All messages of one order workflow share the order id. */
    UUID orderId();
}
