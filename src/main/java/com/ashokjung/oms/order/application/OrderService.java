package com.ashokjung.oms.order.application;

import com.ashokjung.oms.cart.api.CartAccess;
import com.ashokjung.oms.customer.api.CustomerDirectory;
import com.ashokjung.oms.customer.api.CustomerView;
import com.ashokjung.oms.order.api.OrderLookup;
import com.ashokjung.oms.order.api.OrderSnapshot;
import com.ashokjung.oms.order.api.OrderedLine;
import com.ashokjung.oms.order.domain.Order;
import com.ashokjung.oms.order.domain.OrderAmounts;
import com.ashokjung.oms.order.domain.OrderLine;
import com.ashokjung.oms.pricing.api.PriceQuoter;
import com.ashokjung.oms.pricing.api.Quote;
import com.ashokjung.oms.pricing.api.QuoteLine;
import com.ashokjung.oms.shared.application.Actor;
import com.ashokjung.oms.shared.application.IdempotencyStore;
import com.ashokjung.oms.shared.application.PageQuery;
import com.ashokjung.oms.shared.application.PageResult;
import com.ashokjung.oms.shared.application.Role;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.ConflictException;
import com.ashokjung.oms.shared.domain.NotFoundException;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

public class OrderService implements OrderLookup {

    static final Set<String> SORT_FIELDS = Set.of("createdAt", "total", "status");

    private final OrderRepository orders;
    private final CustomerDirectory customers;
    private final PriceQuoter quoter;
    private final CartAccess carts;
    private final OrderProcess process;
    private final IdempotencyStore idempotency;
    private final TransactionRunner transactions;
    private final Clock clock;

    public OrderService(OrderRepository orders, CustomerDirectory customers, PriceQuoter quoter, CartAccess carts,
                        OrderProcess process, IdempotencyStore idempotency, TransactionRunner transactions, Clock clock) {
        this.orders = orders;
        this.customers = customers;
        this.quoter = quoter;
        this.carts = carts;
        this.process = process;
        this.idempotency = idempotency;
        this.transactions = transactions;
        this.clock = clock;
    }

    /** Order, idempotency key, emptied cart and first saga message commit together or not at all. */
    public Order place(Actor actor, PlaceOrder command, String idempotencyKey) {
        IdempotencyStore.requireValid(idempotencyKey);
        CustomerView customer = customers.requireActive(actor.subject());
        return transactions.call(() -> {
            UUID newId = UUID.randomUUID();
            UUID id = idempotency.claim("order:" + customer.id(), idempotencyKey, IdempotencyStore.hash(command), newId);
            if (!id.equals(newId)) {
                return load(id);
            }
            List<QuoteLine> items = command.items() == null ? carts.checkOut(customer.id()) : command.items();
            Quote quote = quoter.quote(command.currency(), items, command.discountCode());
            List<OrderLine> lines = quote.lines().stream()
                    .map(l -> new OrderLine(l.sku(), l.name(), l.quantity(), l.unitPrice())).toList();
            OrderAmounts amounts = new OrderAmounts(quote.subtotal(), quote.discount(), quote.total(), quote.discountCode());
            Order order = Order.place(id, customer.id(), lines, amounts, command.paymentToken(), command.autoConfirm(), clock.instant());
            orders.add(order);
            process.placed(order);
            return order;
        });
    }

    public Order get(Actor actor, UUID id) {
        return transactions.call(() -> visible(actor, id));
    }

    public PageResult<OrderSummary> search(Actor actor, OrderFilter filter, PageQuery page) {
        if (!SORT_FIELDS.contains(page.sort())) {
            throw new BusinessRuleException("invalid-sort", "Sort by one of " + new TreeSet<>(SORT_FIELDS));
        }
        OrderFilter allowed = staff(actor) ? filter : filter.ownedBy(customers.requireActive(actor.subject()).id());
        return transactions.call(() -> orders.search(allowed, page));
    }

    /** For orders placed with autoConfirm=false. Repeating it is harmless. */
    public Order confirm(Actor actor, UUID id) {
        return transactions.call(() -> {
            Order order = visible(actor, id);
            switch (order.status()) {
                case PAYMENT_AUTHORIZED -> {
                    process.confirm(order);
                    orders.update(order);
                }
                case PENDING, INVENTORY_RESERVED -> throw new ConflictException("order-not-ready",
                        "Stock and payment are still being checked; try again shortly");
                case CANCELLING, CANCELLED, REJECTED -> throw new ConflictException("order-state",
                        "An order that is " + order.status() + " cannot be confirmed");
                case CONFIRMED, FULFILLING, SHIPPED, DELIVERED -> { /* already confirmed */ }
            }
            return order;
        });
    }

    public Order cancel(Actor actor, UUID id, String reason) {
        return transactions.call(() -> {
            Order order = visible(actor, id);
            process.cancel(order, reason);
            orders.update(order);
            return order;
        });
    }

    @Override
    public OrderSnapshot requireVisible(Actor actor, UUID orderId) {
        return snapshot(get(actor, orderId));
    }

    @Override
    public OrderSnapshot requireOwned(Actor actor, UUID orderId) {
        return transactions.call(() -> snapshot(orders.findById(orderId).filter(order -> owns(actor, order))
                .orElseThrow(() -> new NotFoundException("Order", orderId))));
    }

    private Order visible(Actor actor, UUID id) {
        return orders.findById(id).filter(order -> staff(actor) || owns(actor, order))
                .orElseThrow(() -> new NotFoundException("Order", id));
    }

    private boolean owns(Actor actor, Order order) {
        return customers.findBySubject(actor.subject()).filter(c -> c.id().equals(order.customerId())).isPresent();
    }

    private static boolean staff(Actor actor) {
        return actor.hasAny(Role.ORDER_MANAGER, Role.FINANCE_ADMIN, Role.ADMIN);
    }

    private Order load(UUID id) {
        return orders.findById(id).orElseThrow(() -> new NotFoundException("Order", id));
    }

    private static OrderSnapshot snapshot(Order order) {
        List<OrderedLine> lines = order.lines().stream()
                .map(l -> new OrderedLine(l.sku(), l.quantity(), l.unitPrice())).toList();
        return new OrderSnapshot(order.id(), order.customerId(), lines, order.amounts().subtotal(), order.amounts().total(),
                order.deliveredAt());
    }
}
