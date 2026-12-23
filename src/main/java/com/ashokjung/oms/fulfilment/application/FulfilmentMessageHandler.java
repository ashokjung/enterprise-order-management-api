package com.ashokjung.oms.fulfilment.application;

import com.ashokjung.oms.fulfilment.api.CancelFulfilment;
import com.ashokjung.oms.fulfilment.api.StartFulfilment;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.messaging.Inbox;
import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import com.ashokjung.oms.shared.messaging.TransactionalMessageHandler;

public class FulfilmentMessageHandler extends TransactionalMessageHandler {

    private final FulfilmentService fulfilment;

    public FulfilmentMessageHandler(FulfilmentService fulfilment, TransactionRunner transactions, Inbox inbox) {
        super(transactions, inbox);
        this.fulfilment = fulfilment;
    }

    @Override
    public String consumer() {
        return "fulfilment";
    }

    @Override
    protected void on(IntegrationMessage message) {
        switch (message) {
            case StartFulfilment command -> fulfilment.start(command);
            case CancelFulfilment command -> fulfilment.cancel(command.orderId());
            default -> unsupported(message);
        }
    }
}
