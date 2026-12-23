package com.ashokjung.oms.platform.messaging;

import com.ashokjung.oms.platform.config.OmsProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * For each consumer: {@code oms.<name>} (work), {@code oms.<name>.retry} (waits, then returns to work) and
 * {@code oms.<name>.dlq} (needs a person). All queues are replicated quorum queues.
 */
@Configuration
public class RabbitTopology {

    public static final String EXCHANGE = "oms.messages";

    static String queue(String consumer) {
        return "oms." + consumer;
    }

    static String retryQueue(String consumer) {
        return queue(consumer) + ".retry";
    }

    static String deadLetterQueue(String consumer) {
        return queue(consumer) + ".dlq";
    }

    @Bean
    Declarables omsTopology(OmsProperties properties) {
        TopicExchange exchange = new TopicExchange(EXCHANGE, true, false);
        List<Declarable> all = new ArrayList<>();
        all.add(exchange);
        Set<String> consumers = new TreeSet<>();
        MessageCatalog.routes().forEach(r -> consumers.addAll(r.consumers()));
        for (String consumer : consumers) {
            Queue work = QueueBuilder.durable(queue(consumer)).quorum().build();
            all.add(work);
            all.add(QueueBuilder.durable(retryQueue(consumer)).quorum()
                    .ttl(Math.toIntExact(properties.retryDelay().toMillis()))
                    .deadLetterExchange("")
                    .deadLetterRoutingKey(queue(consumer))
                    .withArgument("x-dead-letter-strategy", "at-least-once")
                    .withArgument("x-overflow", "reject-publish")
                    .build());
            all.add(QueueBuilder.durable(deadLetterQueue(consumer)).quorum().build());
            MessageCatalog.routes().stream().filter(r -> r.consumers().contains(consumer))
                    .forEach(r -> all.add(BindingBuilder.bind(work).to(exchange).with(r.type())));
        }
        return new Declarables(all);
    }
}
