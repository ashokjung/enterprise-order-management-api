package com.ashokjung.oms.shipment.adapter.persistence;

import com.ashokjung.oms.shipment.domain.TrackingStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;

@Embeddable
record TrackingRow(@Enumerated(EnumType.STRING) @Column(length = 20) TrackingStatus status, String location, Instant occurredAt) {
}
