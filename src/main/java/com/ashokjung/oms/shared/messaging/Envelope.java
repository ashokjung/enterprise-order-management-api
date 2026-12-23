package com.ashokjung.oms.shared.messaging;

import java.time.Instant;
import java.util.UUID;

/** Metadata wrapped around every message. {@code messageId} is what consumers deduplicate on. */
public record Envelope(
        UUID messageId,
        String type,
        int version,
        Instant occurredAt,
        String correlationId,
        String causationId,
        IntegrationMessage payload) {
}
