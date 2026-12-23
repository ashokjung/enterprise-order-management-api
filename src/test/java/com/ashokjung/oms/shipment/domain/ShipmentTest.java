package com.ashokjung.oms.shipment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ashokjung.oms.shared.domain.ConflictException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShipmentTest {

    private static final Instant NOW = Instant.parse("2026-01-15T00:00:00Z");

    @Test
    void trackingOnlyMovesForwardAndEndsAtDelivery() {
        Shipment shipment = new Shipment(UUID.randomUUID(), "DHL", "T-1",
                List.of(new TrackingEvent(TrackingStatus.DISPATCHED, "Warehouse", NOW)), 0);
        shipment.track(TrackingStatus.IN_TRANSIT, "Mumbai", NOW);
        shipment.track(TrackingStatus.IN_TRANSIT, "Pune", NOW);
        assertThatThrownBy(() -> shipment.track(TrackingStatus.DISPATCHED, "x", NOW)).isInstanceOf(ConflictException.class);
        shipment.track(TrackingStatus.DELIVERED, "Door", NOW);
        assertThatThrownBy(() -> shipment.track(TrackingStatus.DELIVERED, "Door", NOW)).isInstanceOf(ConflictException.class);
        assertThat(shipment.events()).hasSize(4);
    }
}
