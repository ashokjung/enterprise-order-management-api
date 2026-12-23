package com.ashokjung.oms.shipment.adapter.persistence;

import com.ashokjung.oms.shipment.domain.Shipment;
import com.ashokjung.oms.shipment.domain.TrackingEvent;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "shipment")
class ShipmentEntity {

    @Id
    UUID orderId;
    String carrier;
    String trackingNumber;
    @ElementCollection
    @CollectionTable(name = "shipment_event", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "line_no")
    List<TrackingRow> events = new ArrayList<>();
    @Version
    Long version;

    /** Tracking only grows, so the new events are the ones after those already stored. */
    void append(Shipment s) {
        s.events().stream().skip(events.size()).toList()
                .forEach(e -> events.add(new TrackingRow(e.status(), e.location(), e.occurredAt())));
    }

    Shipment toDomain() {
        return new Shipment(orderId, carrier, trackingNumber,
                events.stream().map(e -> new TrackingEvent(e.status(), e.location(), e.occurredAt())).toList(), version);
    }
}
