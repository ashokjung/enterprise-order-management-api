package com.ashokjung.oms.platform.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ashokjung.oms.inventory.api.ReserveStock;
import com.ashokjung.oms.inventory.api.StockLine;
import com.ashokjung.oms.payment.api.AuthorizePayment;
import com.ashokjung.oms.shared.domain.Money;
import com.ashokjung.oms.shared.messaging.Envelope;
import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import com.ashokjung.oms.shipment.api.ShipmentDelivered;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class EnvelopeCodecTest {

    private static final String ORDER = "7b1f7f0e-3b51-4c1c-9d0b-0f8f4b7f2a11";

    private final EnvelopeCodec codec = new EnvelopeCodec(JsonMapper.builder().build());

    @Test
    void survivesARoundTrip() {
        UUID id = UUID.fromString(ORDER);
        for (IntegrationMessage message : List.of(
                new ReserveStock(id, List.of(new StockLine("MUG", 2))),
                new AuthorizePayment(id, Money.of("12.50", "EUR"), "tok_visa"),
                new ShipmentDelivered(id, Instant.parse("2026-01-15T10:00:00Z")))) {
            Envelope envelope = MessageCatalog.wrap(message, Instant.parse("2026-01-15T10:00:00Z"));
            assertThat(codec.decode(codec.encode(envelope))).isEqualTo(envelope);
        }
    }

    /** A message as an older or newer producer may have written it. */
    @Test
    void readsPublishedJsonAndIgnoresNewFields() {
        Envelope envelope = codec.decode("""
                {"messageId": "0d2f4a52-4d4e-4a42-8d3a-3f0f0e6f1c22", "type": "payment.authorize.v1", "version": 1,
                 "occurredAt": "2026-01-15T10:00:00Z", "correlationId": "request-42", "causationId": null, "addedLater": true,
                 "payload": {"orderId": "7b1f7f0e-3b51-4c1c-9d0b-0f8f4b7f2a11", "amount": {"amount": 12.50, "currency": "EUR"},
                             "paymentToken": "tok_visa", "addedLater": "x"}}""");
        assertThat(envelope.payload()).isEqualTo(new AuthorizePayment(UUID.fromString(ORDER), Money.of("12.50", "EUR"), "tok_visa"));
        assertThat(envelope.causationId()).isNull();
    }

    @Test
    void refusesUnknownTypesAndMissingFields() {
        assertThatThrownBy(() -> codec.decode("{\"type\": \"nope.v1\"}")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> codec.decode("{\"type\": \"payment.void.v1\"}")).hasMessageContaining("messageId");
    }
}
