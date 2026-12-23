package com.ashokjung.oms.fulfilment.adapter.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface FulfilmentJpaRepository extends JpaRepository<FulfilmentEntity, UUID> {
}
