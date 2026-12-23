package com.ashokjung.oms.shipment.domain;

import com.ashokjung.oms.shared.domain.ConflictException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The parcel's journey with the carrier. Tracking only grows, and stops at delivery. */
public final class Shipment {

    private final UUID orderId;
    private final String carrier;
    private final String trackingNumber;
    private final List<TrackingEvent> events;
    private final long version;

    public Shipment(UUID orderId, String carrier, String trackingNumber, List<TrackingEvent> events, long version) {
        this.orderId = orderId;
        this.carrier = carrier;
        this.trackingNumber = trackingNumber;
        this.events = new ArrayList<>(events);
        this.version = version;
    }

    public void track(TrackingStatus next, String location, Instant at) {
        if (status() == TrackingStatus.DELIVERED) {
            throw new ConflictException("shipment-delivered", "This shipment is already delivered");
        }
        if (next.ordinal() < status().ordinal()) {
            throw new ConflictException("shipment-state", "Tracking cannot go back from " + status() + " to " + next);
        }
        events.add(new TrackingEvent(next, location, at));
    }

    public TrackingStatus status() {
        return events.getLast().status();
    }

    public UUID orderId() {
        return orderId;
    }

    public String carrier() {
        return carrier;
    }

    public String trackingNumber() {
        return trackingNumber;
    }

    public List<TrackingEvent> events() {
        return List.copyOf(events);
    }

    public long version() {
        return version;
    }
}
