package com.ashokjung.oms.shipment.application;

import com.ashokjung.oms.shipment.domain.Shipment;
import java.util.Optional;
import java.util.UUID;

public interface ShipmentRepository {

    Optional<Shipment> find(UUID orderId);

    void add(Shipment shipment);

    void update(Shipment shipment);
}
