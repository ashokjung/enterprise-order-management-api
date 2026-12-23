package com.ashokjung.oms.platform.messaging;

import com.ashokjung.oms.shared.application.TransactionRunner;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Moves committed messages to RabbitMQ. A row is marked only after the broker confirmed it, so a crash in between sends the
 * message again: delivery is at least once. SKIP LOCKED lets several application instances share the work.
 */
@Component
public final class OutboxRelay {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxRelay.class);
    private static final int BATCH = 100;

    private record Row(long seq, UUID id, String type, String body) {
    }

    private final JdbcTemplate jdbc;
    private final BrokerClient broker;
    private final TransactionRunner transactions;

    public OutboxRelay(JdbcTemplate jdbc, BrokerClient broker, TransactionRunner transactions, MeterRegistry metrics) {
        this.jdbc = jdbc;
        this.broker = broker;
        this.transactions = transactions;
        Gauge.builder("oms.outbox.oldest.age", this, OutboxRelay::oldestAgeSeconds)
                .description("Age of the oldest message that is not yet confirmed by the broker")
                .baseUnit("seconds").register(metrics);
    }

    @Scheduled(fixedDelayString = "${oms.outbox-interval:500ms}")
    public void relay() {
        try {
            int sent;
            do {
                sent = transactions.call(this::relayBatch);
            } while (sent == BATCH);
        } catch (RuntimeException e) {
            LOG.warn("Outbox relay failed and will retry: {}", e.toString());
        }
    }

    private int relayBatch() {
        List<Row> rows = jdbc.query("""
                select seq, id, type, body from outbox_message where published_at is null
                order by seq limit ? for update skip locked""",
                (rs, n) -> new Row(rs.getLong(1), rs.getObject(2, UUID.class), rs.getString(3), rs.getString(4)), BATCH);
        Map<Row, CorrelationData> pending = new LinkedHashMap<>();
        for (Row row : rows) {
            pending.put(row, broker.send(RabbitTopology.EXCHANGE, row.type(), row.id().toString(),
                    row.body().getBytes(StandardCharsets.UTF_8), 1, null));
        }
        List<Object[]> confirmed = new ArrayList<>();
        pending.forEach((row, correlation) -> {
            if (broker.confirmed(correlation)) {
                confirmed.add(new Object[] {row.seq()});
            } else {
                LOG.warn("Broker did not confirm message {} of type {}", row.id(), row.type());
            }
        });
        jdbc.batchUpdate("update outbox_message set published_at = now() where seq = ?", confirmed);
        return confirmed.size();
    }

    private double oldestAgeSeconds() {
        Double age = jdbc.queryForObject("""
                select coalesce(extract(epoch from now() - min(created_at)), 0)::float8 from outbox_message
                where published_at is null""", Double.class);
        return age == null ? 0 : age;
    }
}
