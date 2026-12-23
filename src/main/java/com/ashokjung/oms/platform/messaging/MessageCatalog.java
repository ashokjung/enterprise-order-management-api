package com.ashokjung.oms.platform.messaging;

import com.ashokjung.oms.fulfilment.api.CancelFulfilment;
import com.ashokjung.oms.fulfilment.api.FulfilmentCancelled;
import com.ashokjung.oms.fulfilment.api.FulfilmentDispatched;
import com.ashokjung.oms.fulfilment.api.FulfilmentFailed;
import com.ashokjung.oms.fulfilment.api.FulfilmentStarted;
import com.ashokjung.oms.fulfilment.api.StartFulfilment;
import com.ashokjung.oms.inventory.api.CommitStock;
import com.ashokjung.oms.inventory.api.ReleaseStock;
import com.ashokjung.oms.inventory.api.ReserveStock;
import com.ashokjung.oms.inventory.api.RestockItems;
import com.ashokjung.oms.inventory.api.StockRejected;
import com.ashokjung.oms.inventory.api.StockReserved;
import com.ashokjung.oms.payment.api.AuthorizePayment;
import com.ashokjung.oms.payment.api.CapturePayment;
import com.ashokjung.oms.payment.api.PaymentAuthorized;
import com.ashokjung.oms.payment.api.PaymentDeclined;
import com.ashokjung.oms.payment.api.PaymentRefunded;
import com.ashokjung.oms.payment.api.RefundPayment;
import com.ashokjung.oms.payment.api.VoidPayment;
import com.ashokjung.oms.shared.messaging.CorrelationContext;
import com.ashokjung.oms.shared.messaging.Envelope;
import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import com.ashokjung.oms.shipment.api.ShipmentDelivered;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Every message type with its wire name, version and consumers. Queues, bindings and JSON decoding are all derived from this
 * list. A breaking change to a payload gets a new entry with a higher version; the old entry stays until its queue is empty.
 */
public final class MessageCatalog {

    public record Route(Class<? extends IntegrationMessage> payload, String name, int version, Set<String> consumers) {

        /** Doubles as the routing key. */
        public String type() {
            return name + ".v" + version;
        }
    }

    private static final List<Route> ROUTES = List.of(
            route(ReserveStock.class, "inventory.reserve", "inventory"),
            route(ReleaseStock.class, "inventory.release", "inventory"),
            route(CommitStock.class, "inventory.commit", "inventory"),
            route(RestockItems.class, "inventory.restock", "inventory"),
            route(StockReserved.class, "inventory.reserved", "order"),
            route(StockRejected.class, "inventory.rejected", "order"),
            route(AuthorizePayment.class, "payment.authorize", "payment"),
            route(CapturePayment.class, "payment.capture", "payment"),
            route(VoidPayment.class, "payment.void", "payment"),
            route(RefundPayment.class, "payment.refund", "payment"),
            route(PaymentAuthorized.class, "payment.authorized", "order"),
            route(PaymentDeclined.class, "payment.declined", "order"),
            route(PaymentRefunded.class, "payment.refunded", "returns"),
            route(StartFulfilment.class, "fulfilment.start", "fulfilment"),
            route(CancelFulfilment.class, "fulfilment.cancel", "fulfilment"),
            route(FulfilmentStarted.class, "fulfilment.started", "order"),
            route(FulfilmentDispatched.class, "fulfilment.dispatched", "order", "shipment"),
            route(FulfilmentCancelled.class, "fulfilment.cancelled", "order"),
            route(FulfilmentFailed.class, "fulfilment.failed", "order"),
            route(ShipmentDelivered.class, "shipment.delivered", "order"));

    private static final Map<Class<?>, Route> BY_CLASS = ROUTES.stream().collect(Collectors.toMap(Route::payload, r -> r));
    private static final Map<String, Route> BY_TYPE = ROUTES.stream().collect(Collectors.toMap(Route::type, r -> r));

    private MessageCatalog() {
    }

    private static Route route(Class<? extends IntegrationMessage> payload, String name, String... consumers) {
        return new Route(payload, name, 1, Set.of(consumers));
    }

    public static List<Route> routes() {
        return ROUTES;
    }

    public static Route of(IntegrationMessage message) {
        return find(BY_CLASS.get(message.getClass()), message.getClass().getName());
    }

    public static Route of(String type) {
        return find(BY_TYPE.get(type), type);
    }

    /** Wraps a payload with a new message id and the ids of the work that caused it. */
    public static Envelope wrap(IntegrationMessage message, Instant now) {
        Route route = of(message);
        CorrelationContext.Ids ids = CorrelationContext.current();
        return new Envelope(UUID.randomUUID(), route.type(), route.version(), now, ids.correlationId(), ids.causationId(), message);
    }

    private static Route find(Route route, String key) {
        if (route == null) {
            throw new IllegalArgumentException("Not in the message catalog: " + key);
        }
        return route;
    }
}
