package com.ashokjung.oms.returns.adapter.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ReturnJpaRepository extends JpaRepository<ReturnEntity, UUID> {

    List<ReturnEntity> findByOrderIdOrderByCreatedAt(UUID orderId);
}
