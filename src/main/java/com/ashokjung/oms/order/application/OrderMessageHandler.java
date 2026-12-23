package com.ashokjung.oms.order.application;

import com.ashokjung.oms.fulfilment.api.FulfilmentCancelled;
import com.ashokjung.oms.fulfilment.api.FulfilmentDispatched;
import com.ashokjung.oms.fulfilment.api.FulfilmentFailed;
import com.ashokjung.oms.fulfilment.api.FulfilmentStarted;
import com.ashokjung.oms.inventory.api.StockRejected;
import com.ashokjung.oms.inventory.api.StockReserved;
import com.ashokjung.oms.order.domain.Order;
import com.ashokjung.oms.payment.api.PaymentAuthorized;
import com.ashokjung.oms.payment.api.PaymentDeclined;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.domain.NotFoundException;
import com.ashokjung.oms.shared.messaging.Inbox;
import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import com.ashokjung.oms.shared.messaging.TransactionalMessageHandler;
import com.ashokjung.oms.shipment.api.ShipmentDelivered;
import java.time.Clock;

public class OrderMessageHandler extends TransactionalMessageHandler {

    private final OrderRepository orders;
    private final OrderProcess process;
    private final Clock clock;

    public OrderMessageHandler(OrderRepository orders, OrderProcess process, TransactionRunner transactions, Inbox inbox, Clock clock) {
        super(transactions, inbox);
        this.orders = orders;
        this.process = process;
        this.clock = clock;
    }

    @Override
    public String consumer() {
        return "order";
    }

    @Override
    protected void on(IntegrationMessage message) {
        Order order = orders.findById(message.orderId()).orElseThrow(() -> new NotFoundException("Order", message.orderId()));
        switch (message) {
            case StockReserved ignored -> process.stockReserved(order);
            case StockRejected event -> process.stockRejected(order, event.sku());
            case PaymentAuthorized ignored -> process.paymentAuthorized(order);
            case PaymentDeclined event -> process.paymentDeclined(order, event.reason());
            case FulfilmentStarted ignored -> process.fulfilmentStarted(order);
            case FulfilmentDispatched ignored -> process.dispatched(order);
            case FulfilmentCancelled ignored -> process.warehouseStopped(order, "CANCELLED");
            case FulfilmentFailed event -> process.warehouseStopped(order, "FULFILMENT_FAILED: " + event.reason());
            // If this overtakes the dispatch event the transition is refused, and the redelivery succeeds.
            case ShipmentDelivered event -> order.delivered(event.deliveredAt(), clock.instant());
            default -> unsupported(message);
        }
        orders.update(order);
    }
}
