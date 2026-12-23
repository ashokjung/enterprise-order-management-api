package com.ashokjung.oms.returns.adapter.persistence;

import com.ashokjung.oms.platform.persistence.Versions;
import com.ashokjung.oms.returns.application.ReturnRepository;
import com.ashokjung.oms.returns.domain.ReturnRequest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class JpaReturnRepository implements ReturnRepository {

    private final ReturnJpaRepository jpa;
    private final JdbcTemplate jdbc;

    JpaReturnRepository(ReturnJpaRepository jpa, JdbcTemplate jdbc) {
        this.jpa = jpa;
        this.jdbc = jdbc;
    }

    /** There is no row to lock for a return that does not exist yet, hence an advisory lock on the order id. */
    @Override
    public void lockOrder(UUID orderId) {
        jdbc.query("select pg_advisory_xact_lock(hashtextextended(?, 0))",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> { }, "return:" + orderId);
    }

    @Override
    public Optional<ReturnRequest> findById(UUID id) {
        return jpa.findById(id).map(ReturnEntity::toDomain);
    }

    @Override
    public List<ReturnRequest> findByOrder(UUID orderId) {
        return jpa.findByOrderIdOrderByCreatedAt(orderId).stream().map(ReturnEntity::toDomain).toList();
    }

    @Override
    public void add(ReturnRequest r) {
        ReturnEntity entity = new ReturnEntity();
        entity.id = r.id();
        entity.orderId = r.orderId();
        entity.reason = r.reason();
        entity.refund = r.refund().amount();
        entity.currency = r.refund().currency();
        entity.status = r.status();
        entity.createdAt = r.createdAt();
        r.lines().forEach(l -> entity.lines.add(new ReturnLineRow(l.sku(), l.quantity())));
        jpa.save(entity);
    }

    @Override
    public void update(ReturnRequest r) {
        ReturnEntity entity = jpa.findById(r.id()).orElseThrow();
        Versions.requireSame(r.version(), entity.version, r.id());
        entity.status = r.status();
    }
}
