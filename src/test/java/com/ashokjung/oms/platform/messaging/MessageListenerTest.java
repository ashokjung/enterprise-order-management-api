package com.ashokjung.oms.platform.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ashokjung.oms.payment.api.VoidPayment;
import com.ashokjung.oms.platform.config.OmsProperties;
import com.ashokjung.oms.shared.messaging.MessageHandler;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import tools.jackson.databind.json.JsonMapper;

class MessageListenerTest {

    private final EnvelopeCodec codec = new EnvelopeCodec(JsonMapper.builder().build());
    private final BrokerClient broker = mock(BrokerClient.class);
    private final MessageHandler handler = mock(MessageHandler.class);
    private final SimpleMeterRegistry metrics = new SimpleMeterRegistry();
    private MessageListener listener;

    @BeforeEach
    void setUp() {
        when(handler.consumer()).thenReturn("payment");
        when(broker.confirmed(any())).thenReturn(true);
        OmsProperties properties = new OmsProperties(Duration.ofMinutes(15), Duration.ofMinutes(30), Duration.ofSeconds(1), 3, 100, List.of(), true);
        listener = new MessageListener(List.of(handler), codec, broker, metrics, properties);
    }

    private Message message(String body, int attempt) {
        MessageProperties properties = new MessageProperties();
        properties.setConsumerQueue("oms.payment");
        properties.setMessageId("m-1");
        properties.setHeader(BrokerClient.ATTEMPT_HEADER, attempt);
        return new Message(body.getBytes(StandardCharsets.UTF_8), properties);
    }

    private String valid() {
        return codec.encode(MessageCatalog.wrap(new VoidPayment(UUID.randomUUID()), Instant.parse("2026-01-15T10:00:00Z")));
    }

    private void verifySentTo(String queue, int attempt) {
        verify(broker).send(org.mockito.ArgumentMatchers.eq(""), org.mockito.ArgumentMatchers.eq(queue), org.mockito.ArgumentMatchers.eq("m-1"),
                any(), org.mockito.ArgumentMatchers.eq(attempt), anyString());
    }

    @Test
    void handsAMessageToItsConsumer() {
        listener.onMessage(message(valid(), 1));
        verify(handler).handle(any());
        verify(broker, Mockito.never()).confirmed(any());
    }

    @Test
    void retriesAndThenGivesUp() {
        Mockito.doThrow(new IllegalStateException("boom")).when(handler).handle(any());
        listener.onMessage(message(valid(), 1));
        verifySentTo("oms.payment.retry", 2);
        listener.onMessage(message(valid(), 3));
        verifySentTo("oms.payment.dlq", 3);
        assertThat(metrics.counter("oms.messages.dead", "consumer", "payment").count()).isEqualTo(1);
    }

    @Test
    void neverRetriesUnreadableMessages() {
        listener.onMessage(message("not json", 1));
        verifySentTo("oms.payment.dlq", 1);
    }

    @Test
    void keepsTheOriginalWhenTheHandOverIsNotConfirmed() {
        Mockito.doThrow(new IllegalStateException("boom")).when(handler).handle(any());
        when(broker.confirmed(any())).thenReturn(false);
        assertThatThrownBy(() -> listener.onMessage(message(valid(), 1))).isInstanceOf(IllegalStateException.class);
    }
}
