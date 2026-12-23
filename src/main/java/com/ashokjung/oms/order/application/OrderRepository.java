package com.ashokjung.oms.order.application;

import com.ashokjung.oms.order.domain.Order;
import com.ashokjung.oms.order.domain.OrderStatus;
import com.ashokjung.oms.shared.application.PageQuery;
import com.ashokjung.oms.shared.application.PageResult;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface OrderRepository {

    Optional<Order> findById(UUID id);

    void add(Order order);

    /** Fails when somebody else changed the order since it was read. */
    void update(Order order);

    PageResult<OrderSummary> search(OrderFilter filter, PageQuery page);

    List<UUID> findStale(Set<OrderStatus> statuses, Instant updatedBefore, int limit);
}
