package com.ashokjung.oms.shipment.adapter.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ShipmentJpaRepository extends JpaRepository<ShipmentEntity, UUID> {
}
