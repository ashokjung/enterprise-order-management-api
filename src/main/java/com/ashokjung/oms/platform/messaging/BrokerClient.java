package com.ashokjung.oms.platform.messaging;

import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/** Sends persistent messages and tells whether the broker took responsibility for them. */
@Component
public class BrokerClient {

    static final String ATTEMPT_HEADER = "x-oms-attempt";
    static final String ERROR_HEADER = "x-oms-error";
    private static final long CONFIRM_TIMEOUT_SECONDS = 10;

    private final RabbitTemplate rabbit;

    public BrokerClient(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    public CorrelationData send(String exchange, String routingKey, String messageId, byte[] body, int attempt, String error) {
        MessageBuilder builder = MessageBuilder.withBody(body);
        builder.setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .setMessageId(messageId)
                .setHeader(ATTEMPT_HEADER, attempt);
        if (error != null) {
            builder.setHeader(ERROR_HEADER, error);
        }
        CorrelationData correlation = new CorrelationData(UUID.randomUUID().toString());
        rabbit.send(exchange, routingKey, builder.build(), correlation);
        return correlation;
    }

    /** True only if the broker confirmed the message and routed it to at least one queue. */
    public boolean confirmed(CorrelationData correlation) {
        try {
            return correlation.getFuture().get(CONFIRM_TIMEOUT_SECONDS, TimeUnit.SECONDS).ack() && correlation.getReturned() == null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException | TimeoutException e) {
            return false;
        }
    }
}
