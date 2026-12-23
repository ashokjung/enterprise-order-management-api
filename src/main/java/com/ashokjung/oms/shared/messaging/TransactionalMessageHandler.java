package com.ashokjung.oms.shared.messaging;

import com.ashokjung.oms.shared.application.TransactionRunner;

/** Runs the business effect, the inbox entry and any outgoing messages in one transaction. */
public abstract class TransactionalMessageHandler implements MessageHandler {

    private final TransactionRunner transactions;
    private final Inbox inbox;

    protected TransactionalMessageHandler(TransactionRunner transactions, Inbox inbox) {
        this.transactions = transactions;
        this.inbox = inbox;
    }

    @Override
    public final void handle(Envelope envelope) {
        transactions.run(() -> {
            if (inbox.claim(consumer(), envelope.messageId())) {
                on(envelope.payload());
            }
        });
    }

    protected abstract void on(IntegrationMessage message);

    protected final void unsupported(IntegrationMessage message) {
        throw new IllegalArgumentException(consumer() + " cannot handle " + message.getClass().getSimpleName());
    }
}
