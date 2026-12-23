package com.ashokjung.oms.returns.application;

import com.ashokjung.oms.inventory.api.RestockItems;
import com.ashokjung.oms.inventory.api.StockLine;
import com.ashokjung.oms.order.api.OrderLookup;
import com.ashokjung.oms.order.api.OrderSnapshot;
import com.ashokjung.oms.payment.api.RefundPayment;
import com.ashokjung.oms.returns.domain.ReturnPolicy;
import com.ashokjung.oms.returns.domain.ReturnRequest;
import com.ashokjung.oms.returns.domain.ReturnStatus;
import com.ashokjung.oms.shared.application.Actor;
import com.ashokjung.oms.shared.application.IdempotencyStore;
import com.ashokjung.oms.shared.application.Role;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.domain.Money;
import com.ashokjung.oms.shared.domain.NotFoundException;
import com.ashokjung.oms.shared.messaging.MessagePublisher;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;

public class ReturnService {

    private final ReturnRepository returns;
    private final OrderLookup orders;
    private final MessagePublisher publisher;
    private final IdempotencyStore idempotency;
    private final TransactionRunner transactions;
    private final Clock clock;

    public ReturnService(ReturnRepository returns, OrderLookup orders, MessagePublisher publisher, IdempotencyStore idempotency,
                         TransactionRunner transactions, Clock clock) {
        this.returns = returns;
        this.orders = orders;
        this.publisher = publisher;
        this.idempotency = idempotency;
        this.transactions = transactions;
        this.clock = clock;
    }

    public ReturnRequest request(Actor actor, RequestReturn command, String idempotencyKey) {
        IdempotencyStore.requireValid(idempotencyKey);
        return transactions.call(() -> {
            OrderSnapshot order = orders.requireOwned(actor, command.orderId());
            UUID newId = UUID.randomUUID();
            UUID id = idempotency.claim("return:" + order.customerId(), idempotencyKey, IdempotencyStore.hash(command), newId);
            if (!id.equals(newId)) {
                return load(id);
            }
            returns.lockOrder(order.id());
            Instant now = clock.instant();
            Money refund = ReturnPolicy.refundFor(order, returns.findByOrder(order.id()), command.lines(), now);
            ReturnRequest created = new ReturnRequest(id, order.id(), command.lines(), command.reason(), refund,
                    ReturnStatus.REQUESTED, now, 0);
            returns.add(created);
            return created;
        });
    }

    public ReturnRequest get(Actor actor, UUID id) {
        return transactions.call(() -> {
            ReturnRequest found = load(id);
            try {
                orders.requireVisible(actor, found.orderId());
            } catch (NotFoundException e) {
                throw new NotFoundException("Return", id);
            }
            return found;
        });
    }

    public ReturnRequest approve(Actor actor, UUID id) {
        return change(actor, id, ReturnRequest::approve);
    }

    public ReturnRequest reject(Actor actor, UUID id) {
        return change(actor, id, ReturnRequest::reject);
    }

    /** The goods are back: refund the customer and put the items back in stock. */
    public ReturnRequest receive(Actor actor, UUID id) {
        return change(actor, id, request -> {
            request.received();
            if (request.refund().positive()) {
                publisher.publish(new RefundPayment(id, request.orderId(), request.refund()));
            } else {
                request.refunded();
            }
            publisher.publish(new RestockItems(id, request.orderId(),
                    request.lines().stream().map(l -> new StockLine(l.sku(), l.quantity())).toList()));
        });
    }

    public void refunded(UUID id) {
        transactions.run(() -> {
            ReturnRequest request = load(id);
            if (request.status() == ReturnStatus.RECEIVED) {
                request.refunded();
                returns.update(request);
            }
        });
    }

    private ReturnRequest change(Actor actor, UUID id, Consumer<ReturnRequest> change) {
        actor.requireAny(Role.ORDER_MANAGER, Role.ADMIN);
        return transactions.call(() -> {
            ReturnRequest request = load(id);
            change.accept(request);
            returns.update(request);
            return request;
        });
    }

    private ReturnRequest load(UUID id) {
        return returns.findById(id).orElseThrow(() -> new NotFoundException("Return", id));
    }
}
