package com.ashokjung.oms.shipment.adapter.persistence;

import com.ashokjung.oms.platform.persistence.Versions;
import com.ashokjung.oms.shipment.application.ShipmentRepository;
import com.ashokjung.oms.shipment.domain.Shipment;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaShipmentRepository implements ShipmentRepository {

    private final ShipmentJpaRepository jpa;

    JpaShipmentRepository(ShipmentJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Shipment> find(UUID orderId) {
        return jpa.findById(orderId).map(ShipmentEntity::toDomain);
    }

    @Override
    public void add(Shipment shipment) {
        ShipmentEntity entity = new ShipmentEntity();
        entity.orderId = shipment.orderId();
        entity.carrier = shipment.carrier();
        entity.trackingNumber = shipment.trackingNumber();
        entity.append(shipment);
        jpa.save(entity);
    }

    @Override
    public void update(Shipment shipment) {
        ShipmentEntity entity = jpa.findById(shipment.orderId()).orElseThrow();
        Versions.requireSame(shipment.version(), entity.version, shipment.orderId());
        entity.append(shipment);
    }
}
