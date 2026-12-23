package com.ashokjung.oms.shipment.application;

import com.ashokjung.oms.fulfilment.api.FulfilmentDispatched;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.messaging.Inbox;
import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import com.ashokjung.oms.shared.messaging.TransactionalMessageHandler;

public class ShipmentMessageHandler extends TransactionalMessageHandler {

    private final ShipmentService shipments;

    public ShipmentMessageHandler(ShipmentService shipments, TransactionRunner transactions, Inbox inbox) {
        super(transactions, inbox);
        this.shipments = shipments;
    }

    @Override
    public String consumer() {
        return "shipment";
    }

    @Override
    protected void on(IntegrationMessage message) {
        if (message instanceof FulfilmentDispatched event) {
            shipments.create(event);
        } else {
            unsupported(message);
        }
    }
}
