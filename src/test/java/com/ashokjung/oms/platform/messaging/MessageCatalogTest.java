package com.ashokjung.oms.platform.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class MessageCatalogTest {

    @Test
    void everyTypeIsUniqueAndHasAConsumer() {
        List<MessageCatalog.Route> routes = MessageCatalog.routes();
        assertThat(routes.stream().map(MessageCatalog.Route::type).distinct()).hasSize(routes.size());
        assertThat(routes.stream().map(MessageCatalog.Route::payload).distinct()).hasSize(routes.size());
        assertThat(routes).allMatch(r -> !r.consumers().isEmpty());
        assertThatThrownBy(() -> MessageCatalog.of("unknown.v1")).isInstanceOf(IllegalArgumentException.class);
    }

    /** The wire contract. When this fails you changed a published schema: add a new version instead of editing this list. */
    @Test
    void publishedSchemasDoNotChange() {
        String actual = MessageCatalog.routes().stream()
                .map(r -> r.type() + " " + Arrays.stream(r.payload().getRecordComponents())
                        .map(c -> c.getName() + ":" + c.getType().getSimpleName()).collect(Collectors.joining(",")))
                .collect(Collectors.joining("\n"));
        assertThat(actual).isEqualTo("""
                inventory.reserve.v1 orderId:UUID,lines:List
                inventory.release.v1 orderId:UUID
                inventory.commit.v1 orderId:UUID
                inventory.restock.v1 returnId:UUID,orderId:UUID,lines:List
                inventory.reserved.v1 orderId:UUID
                inventory.rejected.v1 orderId:UUID,sku:String
                payment.authorize.v1 orderId:UUID,amount:Money,paymentToken:String
                payment.capture.v1 orderId:UUID
                payment.void.v1 orderId:UUID
                payment.refund.v1 returnId:UUID,orderId:UUID,amount:Money
                payment.authorized.v1 orderId:UUID
                payment.declined.v1 orderId:UUID,reason:String
                payment.refunded.v1 returnId:UUID,orderId:UUID,amount:Money
                fulfilment.start.v1 orderId:UUID,lines:List
                fulfilment.cancel.v1 orderId:UUID
                fulfilment.started.v1 orderId:UUID
                fulfilment.dispatched.v1 orderId:UUID,carrier:String,trackingNumber:String
                fulfilment.cancelled.v1 orderId:UUID
                fulfilment.failed.v1 orderId:UUID,reason:String
                shipment.delivered.v1 orderId:UUID,deliveredAt:Instant""");
    }
}
