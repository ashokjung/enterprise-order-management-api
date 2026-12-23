package com.ashokjung.oms.returns.application;

import com.ashokjung.oms.payment.api.PaymentRefunded;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.messaging.Inbox;
import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import com.ashokjung.oms.shared.messaging.TransactionalMessageHandler;

public class ReturnMessageHandler extends TransactionalMessageHandler {

    private final ReturnService returns;

    public ReturnMessageHandler(ReturnService returns, TransactionRunner transactions, Inbox inbox) {
        super(transactions, inbox);
        this.returns = returns;
    }

    @Override
    public String consumer() {
        return "returns";
    }

    @Override
    protected void on(IntegrationMessage message) {
        if (message instanceof PaymentRefunded event) {
            returns.refunded(event.returnId());
        } else {
            unsupported(message);
        }
    }
}
