package com.ashokjung.oms.returns.domain;

import com.ashokjung.oms.order.api.OrderSnapshot;
import com.ashokjung.oms.order.api.OrderedLine;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.ConflictException;
import com.ashokjung.oms.shared.domain.Money;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Decides whether goods may come back and how much money goes with them. */
public final class ReturnPolicy {

    public static final Duration WINDOW = Duration.ofDays(30);

    private ReturnPolicy() {
    }

    /**
     * Refunds are calculated on everything returned so far, less what earlier returns already refunded. Rounding
     * differences therefore cancel out, and returning every item always refunds exactly the amount paid.
     */
    public static Money refundFor(OrderSnapshot order, List<ReturnRequest> earlier, List<ReturnLine> requested, Instant now) {
        if (order.deliveredAt() == null) {
            throw new ConflictException("order-state", "Only a delivered order can be returned");
        }
        if (now.isAfter(order.deliveredAt().plus(WINDOW))) {
            throw new BusinessRuleException("return-window-closed", "Returns are possible for 30 days after delivery");
        }
        if (requested.isEmpty()) {
            throw new BusinessRuleException("no-items", "At least one item is needed");
        }
        List<ReturnRequest> counted = earlier.stream().filter(r -> r.status() != ReturnStatus.REJECTED).toList();
        Map<String, Integer> returned = new HashMap<>();
        counted.forEach(r -> r.lines().forEach(l -> returned.merge(l.sku(), l.quantity(), Integer::sum)));
        for (ReturnLine line : requested) {
            if (line.quantity() < 1) {
                throw new BusinessRuleException("invalid-quantity", "Quantity must be at least 1");
            }
            returned.merge(line.sku(), line.quantity(), Integer::sum);
        }
        Money value = Money.zero(order.total().currency());
        for (OrderedLine line : order.lines()) {
            Integer quantity = returned.remove(line.sku());
            if (quantity != null) {
                if (quantity > line.quantity()) {
                    throw new BusinessRuleException("return-exceeds-order", "More of " + line.sku() + " returned than ordered");
                }
                value = value.plus(line.unitPrice().times(quantity));
            }
        }
        if (!returned.isEmpty()) {
            throw new BusinessRuleException("return-unknown-item", "Not part of this order: " + new TreeSet<>(returned.keySet()));
        }
        Money alreadyRefunded = counted.stream().map(ReturnRequest::refund).reduce(Money.zero(value.currency()), Money::plus);
        return order.total().prorate(value, order.subtotal()).minus(alreadyRefunded);
    }
}
