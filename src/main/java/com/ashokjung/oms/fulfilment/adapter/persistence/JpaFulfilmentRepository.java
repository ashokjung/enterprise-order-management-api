package com.ashokjung.oms.fulfilment.adapter.persistence;

import com.ashokjung.oms.fulfilment.application.FulfilmentRepository;
import com.ashokjung.oms.fulfilment.domain.FulfilmentTask;
import com.ashokjung.oms.platform.persistence.Versions;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaFulfilmentRepository implements FulfilmentRepository {

    private final FulfilmentJpaRepository jpa;

    JpaFulfilmentRepository(FulfilmentJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<FulfilmentTask> find(UUID orderId) {
        return jpa.findById(orderId).map(FulfilmentEntity::toDomain);
    }

    @Override
    public void add(FulfilmentTask task) {
        FulfilmentEntity entity = new FulfilmentEntity();
        entity.orderId = task.orderId();
        entity.status = task.status();
        task.lines().forEach(l -> entity.lines.add(new FulfilmentLineRow(l.sku(), l.quantity())));
        jpa.save(entity);
    }

    @Override
    public void update(FulfilmentTask task) {
        FulfilmentEntity entity = jpa.findById(task.orderId()).orElseThrow();
        Versions.requireSame(task.version(), entity.version, task.orderId());
        entity.status = task.status();
    }
}
