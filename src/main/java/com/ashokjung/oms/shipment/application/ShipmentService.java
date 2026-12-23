package com.ashokjung.oms.shipment.application;

import com.ashokjung.oms.fulfilment.api.FulfilmentDispatched;
import com.ashokjung.oms.order.api.OrderLookup;
import com.ashokjung.oms.shared.application.Actor;
import com.ashokjung.oms.shared.application.Role;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.domain.NotFoundException;
import com.ashokjung.oms.shared.messaging.MessagePublisher;
import com.ashokjung.oms.shipment.api.ShipmentDelivered;
import com.ashokjung.oms.shipment.domain.Shipment;
import com.ashokjung.oms.shipment.domain.TrackingEvent;
import com.ashokjung.oms.shipment.domain.TrackingStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class ShipmentService {

    private final ShipmentRepository shipments;
    private final OrderLookup orders;
    private final MessagePublisher publisher;
    private final TransactionRunner transactions;
    private final Clock clock;

    public ShipmentService(ShipmentRepository shipments, OrderLookup orders, MessagePublisher publisher,
                           TransactionRunner transactions, Clock clock) {
        this.shipments = shipments;
        this.orders = orders;
        this.publisher = publisher;
        this.transactions = transactions;
        this.clock = clock;
    }

    public void create(FulfilmentDispatched event) {
        transactions.run(() -> {
            if (shipments.find(event.orderId()).isEmpty()) {
                TrackingEvent first = new TrackingEvent(TrackingStatus.DISPATCHED, "Warehouse", clock.instant());
                shipments.add(new Shipment(event.orderId(), event.carrier(), event.trackingNumber(), List.of(first), 0));
            }
        });
    }

    /** Visible to whoever may see the order. */
    public Shipment tracking(Actor actor, UUID orderId) {
        return transactions.call(() -> {
            orders.requireVisible(actor, orderId);
            return load(orderId);
        });
    }

    public Shipment track(Actor actor, UUID orderId, TrackingStatus status, String location) {
        actor.requireAny(Role.ORDER_MANAGER, Role.ADMIN);
        return transactions.call(() -> {
            Shipment shipment = load(orderId);
            Instant now = clock.instant();
            shipment.track(status, location, now);
            shipments.update(shipment);
            if (status == TrackingStatus.DELIVERED) {
                publisher.publish(new ShipmentDelivered(orderId, now));
            }
            return shipment;
        });
    }

    private Shipment load(UUID orderId) {
        return shipments.find(orderId).orElseThrow(() -> new NotFoundException("Shipment for order", orderId));
    }
}
