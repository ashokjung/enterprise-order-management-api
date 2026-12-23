package com.ashokjung.oms.order.adapter.persistence;

import com.ashokjung.oms.order.domain.Order;
import com.ashokjung.oms.order.domain.OrderAmounts;
import com.ashokjung.oms.order.domain.OrderLine;
import com.ashokjung.oms.order.domain.OrderStatus;
import com.ashokjung.oms.shared.domain.Money;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "customer_order")
class OrderEntity {

    @Id
    UUID id;
    UUID customerId;
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    OrderStatus status;
    String currency;
    BigDecimal subtotal;
    BigDecimal discount;
    BigDecimal total;
    String discountCode;
    String paymentToken;
    boolean autoConfirm;
    String closeReason;
    Instant createdAt;
    Instant updatedAt;
    Instant deliveredAt;
    @ElementCollection
    @CollectionTable(name = "order_line", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "line_no")
    List<OrderLineRow> lines = new ArrayList<>();
    @Version
    Long version;

    static OrderEntity create(Order o) {
        OrderEntity e = new OrderEntity();
        e.id = o.id();
        e.customerId = o.customerId();
        e.currency = o.amounts().total().currency();
        e.subtotal = o.amounts().subtotal().amount();
        e.discount = o.amounts().discount().amount();
        e.total = o.amounts().total().amount();
        e.discountCode = o.amounts().discountCode();
        e.paymentToken = o.paymentToken();
        e.autoConfirm = o.autoConfirm();
        e.createdAt = o.createdAt();
        o.lines().forEach(l -> e.lines.add(new OrderLineRow(l.sku(), l.name(), l.quantity(), l.unitPrice().amount())));
        e.copyState(o);
        return e;
    }

    /** Only what may change after creation; lines and amounts never do. */
    void copyState(Order o) {
        status = o.status();
        closeReason = o.closeReason();
        updatedAt = o.updatedAt();
        deliveredAt = o.deliveredAt();
    }

    Order toDomain() {
        OrderAmounts amounts = new OrderAmounts(money(subtotal), money(discount), money(total), discountCode);
        List<OrderLine> domainLines = lines.stream()
                .map(l -> new OrderLine(l.sku(), l.name(), l.quantity(), money(l.unitPrice()))).toList();
        return new Order(id, customerId, domainLines, amounts,
                paymentToken, autoConfirm, status, closeReason, createdAt, updatedAt, deliveredAt, version);
    }

    private Money money(BigDecimal amount) {
        return new Money(amount, currency);
    }
}
