package com.ashokjung.oms.order.adapter.persistence;

import com.ashokjung.oms.order.application.OrderFilter;
import com.ashokjung.oms.order.application.OrderRepository;
import com.ashokjung.oms.order.application.OrderSummary;
import com.ashokjung.oms.order.domain.Order;
import com.ashokjung.oms.order.domain.OrderStatus;
import com.ashokjung.oms.platform.persistence.Versions;
import com.ashokjung.oms.shared.application.PageQuery;
import com.ashokjung.oms.shared.application.PageResult;
import com.ashokjung.oms.shared.domain.Money;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaOrderRepository implements OrderRepository {

    private final OrderJpaRepository jpa;
    private final EntityManager entities;

    JpaOrderRepository(OrderJpaRepository jpa, EntityManager entities) {
        this.jpa = jpa;
        this.entities = entities;
    }

    @Override
    public Optional<Order> findById(UUID id) {
        return jpa.findById(id).map(OrderEntity::toDomain);
    }

    @Override
    public void add(Order order) {
        jpa.save(OrderEntity.create(order));
    }

    @Override
    public void update(Order order) {
        OrderEntity entity = jpa.findById(order.id()).orElseThrow();
        Versions.requireSame(order.version(), entity.version, order.id());
        entity.copyState(order);
    }

    /** Builds the condition only from the filters in use, so PostgreSQL can pick the matching index. */
    @Override
    public PageResult<OrderSummary> search(OrderFilter filter, PageQuery page) {
        Map<String, Object> values = new LinkedHashMap<>();
        StringBuilder where = new StringBuilder(" where 1 = 1");
        add(where, values, " and o.customerId = :customerId", "customerId", filter.customerId());
        add(where, values, " and o.status = :status", "status", filter.status());
        add(where, values, " and o.createdAt >= :createdFrom", "createdFrom", filter.createdFrom());
        add(where, values, " and o.createdAt < :createdTo", "createdTo", filter.createdTo());

        // The sort field is chosen from this fixed list and never copied from the request.
        String sort = switch (page.sort()) {
            case "total" -> "o.total";
            case "status" -> "o.status";
            default -> "o.createdAt";
        };
        TypedQuery<Object[]> query = entities.createQuery(
                "select o.id, o.customerId, o.status, o.total, o.currency, o.createdAt from OrderEntity o" + where
                        + " order by " + sort + (page.descending() ? " desc" : " asc") + ", o.id", Object[].class);
        TypedQuery<Long> count = entities.createQuery("select count(o) from OrderEntity o" + where, Long.class);
        values.forEach((name, value) -> {
            query.setParameter(name, value);
            count.setParameter(name, value);
        });
        List<OrderSummary> items = query.setFirstResult(Math.toIntExact(page.offset())).setMaxResults(page.size()).getResultList().stream()
                .map(r -> new OrderSummary((UUID) r[0], (UUID) r[1], (OrderStatus) r[2],
                        new Money((BigDecimal) r[3], (String) r[4]), (Instant) r[5]))
                .toList();
        return new PageResult<>(items, page.page(), page.size(), count.getSingleResult());
    }

    @Override
    public List<UUID> findStale(Set<OrderStatus> statuses, Instant updatedBefore, int limit) {
        return entities.createQuery("""
                        select o.id from OrderEntity o where o.status in (:statuses) and o.updatedAt < :before
                        order by o.updatedAt""", UUID.class)
                .setParameter("statuses", statuses).setParameter("before", updatedBefore).setMaxResults(limit).getResultList();
    }

    private static void add(StringBuilder where, Map<String, Object> values, String condition, String name, Object value) {
        if (value != null) {
            where.append(condition);
            values.put(name, value);
        }
    }
}
