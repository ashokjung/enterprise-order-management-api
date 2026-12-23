package com.ashokjung.oms.platform.messaging;

import com.ashokjung.oms.shared.messaging.Envelope;
import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import com.ashokjung.oms.shared.messaging.MessagePublisher;
import java.time.Clock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Stores the message in the caller's transaction. It can therefore never exist without the change that caused it. */
@Component
public class OutboxPublisher implements MessagePublisher {

    private final JdbcTemplate jdbc;
    private final EnvelopeCodec codec;
    private final Clock clock;

    public OutboxPublisher(JdbcTemplate jdbc, EnvelopeCodec codec, Clock clock) {
        this.jdbc = jdbc;
        this.codec = codec;
        this.clock = clock;
    }

    @Override
    public void publish(IntegrationMessage message) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Messages must be published inside a transaction");
        }
        Envelope envelope = MessageCatalog.wrap(message, clock.instant());
        jdbc.update("insert into outbox_message (id, type, body) values (?, ?, ?)",
                envelope.messageId(), envelope.type(), codec.encode(envelope));
    }
}
