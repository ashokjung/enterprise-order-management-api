package com.ashokjung.oms.shared.messaging;

/** Port to the transactional outbox. Publishing outside a transaction is an error. */
public interface MessagePublisher {

    void publish(IntegrationMessage message);
}
