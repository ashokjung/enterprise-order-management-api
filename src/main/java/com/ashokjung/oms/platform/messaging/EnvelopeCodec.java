package com.ashokjung.oms.platform.messaging;

import com.ashokjung.oms.shared.messaging.Envelope;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** JSON form of an envelope. Readers ignore unknown fields, so adding an optional field is not a breaking change. */
@Component
public class EnvelopeCodec {

    private final JsonMapper json;

    public EnvelopeCodec(JsonMapper json) {
        this.json = json;
    }

    public String encode(Envelope envelope) {
        return json.writeValueAsString(envelope);
    }

    public Envelope decode(String text) {
        JsonNode root = json.readTree(text);
        String type = required(root, "type");
        MessageCatalog.Route route = MessageCatalog.of(type);
        JsonNode causation = root.get("causationId");
        return new Envelope(
                UUID.fromString(required(root, "messageId")),
                type,
                route.version(),
                Instant.parse(required(root, "occurredAt")),
                required(root, "correlationId"),
                causation == null || causation.isNull() ? null : causation.asString(),
                json.treeToValue(root.get("payload"), route.payload()));
    }

    private static String required(JsonNode root, String field) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            throw new IllegalArgumentException("Envelope field missing: " + field);
        }
        return node.asString();
    }
}
