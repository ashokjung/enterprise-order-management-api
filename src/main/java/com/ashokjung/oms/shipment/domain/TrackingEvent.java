package com.ashokjung.oms.shipment.domain;

import java.time.Instant;

public record TrackingEvent(TrackingStatus status, String location, Instant occurredAt) {
}
