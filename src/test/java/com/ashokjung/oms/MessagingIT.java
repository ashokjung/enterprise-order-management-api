package com.ashokjung.oms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ashokjung.oms.inventory.api.ReleaseStock;
import com.ashokjung.oms.inventory.api.RestockItems;
import com.ashokjung.oms.inventory.api.StockLine;
import com.ashokjung.oms.inventory.api.StockReserved;
import com.ashokjung.oms.platform.messaging.EnvelopeCodec;
import com.ashokjung.oms.platform.messaging.MessageCatalog;
import com.ashokjung.oms.platform.messaging.RabbitTopology;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.messaging.Envelope;
import com.ashokjung.oms.shared.messaging.MessagePublisher;
import com.ashokjung.oms.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;

/** Retry, dead-lettering, deduplication and the outbox against a real broker. */
class MessagingIT extends IntegrationTest {

    @Autowired
    private RabbitTemplate rabbit;
    @Autowired
    private EnvelopeCodec codec;
    @Autowired
    private MessagePublisher publisher;
    @Autowired
    private TransactionRunner transactions;

    private static Message message(String body) {
        return MessageBuilder.withBody(body.getBytes(StandardCharsets.UTF_8)).setMessageId(UUID.randomUUID().toString()).build();
    }

    private long deadLetters(String consumer) {
        Long count = rabbit.execute(channel -> channel.messageCount("oms." + consumer + ".dlq"));
        return count == null ? 0 : count;
    }

    @Test
    void appliesADuplicateOnce() throws Exception {
        String sku = sell(5);
        UUID order = UUID.randomUUID();
        Envelope envelope = MessageCatalog.wrap(new RestockItems(UUID.randomUUID(), order, List.of(new StockLine(sku, 1))), Instant.now());
        String body = codec.encode(envelope);
        for (int i = 0; i < 5; i++) {
            rabbit.send(RabbitTopology.EXCHANGE, envelope.type(), message(body));
        }
        eventually(() -> onHand(sku) == 6);
        TimeUnit.SECONDS.sleep(1);
        assertThat(onHand(sku)).isEqualTo(6);
    }

    private int onHand(String sku) {
        Integer value = jdbc.queryForObject("select on_hand from stock_item where sku = ?", Integer.class, sku);
        return value == null ? 0 : value;
    }

    @Test
    void parksUnreadableAndHopelessMessages() throws Exception {
        long before = deadLetters("order");
        rabbit.send(RabbitTopology.EXCHANGE, "inventory.reserved.v1", message("not json"));
        Envelope unknownOrder = MessageCatalog.wrap(new StockReserved(UUID.randomUUID()), Instant.now());
        rabbit.send(RabbitTopology.EXCHANGE, unknownOrder.type(), message(codec.encode(unknownOrder)));
        eventually(() -> deadLetters("order") == before + 2);
        assertThat(jdbc.queryForObject("select count(*) from inbox_message where message_id = ?", Integer.class, unknownOrder.messageId())).isZero();
    }

    @Test
    void rollsTheMessageBackWithTheTransaction() {
        UUID order = UUID.randomUUID();
        assertThatThrownBy(() -> transactions.run(() -> {
            publisher.publish(new ReleaseStock(order));
            throw new IllegalStateException("rollback");
        })).hasMessage("rollback");
        assertThat(jdbc.queryForObject("select count(*) from outbox_message where body like ?", Integer.class, "%" + order + "%")).isZero();
        assertThatThrownBy(() -> publisher.publish(new ReleaseStock(order))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void marksMessagesOnlyAfterTheBrokerConfirmed() throws Exception {
        UUID order = UUID.randomUUID();
        transactions.run(() -> publisher.publish(new ReleaseStock(order)));
        eventually(() -> Integer.valueOf(1).equals(jdbc.queryForObject(
                "select count(*) from outbox_message where published_at is not null and body like ?", Integer.class, "%" + order + "%")));
    }
}
