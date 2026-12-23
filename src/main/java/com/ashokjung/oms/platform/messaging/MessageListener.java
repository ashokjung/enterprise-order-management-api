package com.ashokjung.oms.platform.messaging;

import com.ashokjung.oms.platform.config.OmsProperties;
import com.ashokjung.oms.shared.messaging.CorrelationContext;
import com.ashokjung.oms.shared.messaging.Envelope;
import com.ashokjung.oms.shared.messaging.MessageHandler;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.stereotype.Component;

/**
 * The single entry point for messages. A failed message waits in the retry queue; after the last attempt it goes to the
 * dead-letter queue. The original is acknowledged only when that hand-over is confirmed, so no failure can lose a message.
 */
@Component
public class MessageListener {

    private static final Logger LOG = LoggerFactory.getLogger(MessageListener.class);
    private static final String QUEUE_PREFIX = "oms.";

    private final Map<String, MessageHandler> handlers;
    private final EnvelopeCodec codec;
    private final BrokerClient broker;
    private final MeterRegistry metrics;
    private final int maxAttempts;

    public MessageListener(List<MessageHandler> handlers, EnvelopeCodec codec, BrokerClient broker, MeterRegistry metrics,
                           OmsProperties properties) {
        this.handlers = handlers.stream().collect(Collectors.toMap(MessageHandler::consumer, h -> h));
        this.codec = codec;
        this.broker = broker;
        this.metrics = metrics;
        this.maxAttempts = properties.maxAttempts();
    }

    @RabbitListener(queues = {"oms.order", "oms.inventory", "oms.payment", "oms.fulfilment", "oms.shipment", "oms.returns"})
    public void onMessage(Message message) {
        MessageProperties properties = message.getMessageProperties();
        String consumer = Objects.requireNonNull(properties.getConsumerQueue(), "consumer queue").substring(QUEUE_PREFIX.length());
        int attempt = properties.getHeader(BrokerClient.ATTEMPT_HEADER) instanceof Number n ? n.intValue() : 1;
        Envelope envelope;
        try {
            envelope = codec.decode(new String(message.getBody(), StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            handOver(RabbitTopology.deadLetterQueue(consumer), message, attempt, e);
            metrics.counter("oms.messages.dead", "consumer", consumer).increment();
            LOG.error("Unreadable message moved to the dead-letter queue of {}", consumer, e);
            return;
        }
        MDC.put("correlationId", envelope.correlationId());
        try {
            CorrelationContext.runWith(envelope.correlationId(), envelope.messageId().toString(),
                    () -> handlers.get(consumer).handle(envelope));
        } catch (RuntimeException e) {
            failed(consumer, message, envelope, attempt, e);
        } finally {
            MDC.remove("correlationId");
        }
    }

    private void failed(String consumer, Message message, Envelope envelope, int attempt, RuntimeException error) {
        if (attempt < maxAttempts) {
            handOver(RabbitTopology.retryQueue(consumer), message, attempt + 1, error);
            LOG.warn("{} failed on {} (attempt {} of {}): {}", consumer, envelope.type(), attempt, maxAttempts, error.toString());
        } else {
            handOver(RabbitTopology.deadLetterQueue(consumer), message, attempt, error);
            metrics.counter("oms.messages.dead", "consumer", consumer).increment();
            LOG.error("{} gave up on {} {}", consumer, envelope.type(), envelope.messageId(), error);
        }
    }

    /** Throwing makes RabbitMQ deliver the original again, which is safe because every consumer deduplicates. */
    private void handOver(String queue, Message message, int attempt, RuntimeException error) {
        CorrelationData sent = broker.send("", queue, message.getMessageProperties().getMessageId(), message.getBody(), attempt,
                error.getClass().getSimpleName());
        if (!broker.confirmed(sent)) {
            throw new IllegalStateException("Could not move the message to " + queue, error);
        }
    }
}
