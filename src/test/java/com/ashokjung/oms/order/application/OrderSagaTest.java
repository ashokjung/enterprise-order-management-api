package com.ashokjung.oms.order.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ashokjung.oms.fulfilment.api.StartFulfilment;
import com.ashokjung.oms.inventory.api.StockReserved;
import com.ashokjung.oms.inventory.domain.StockLevel;
import com.ashokjung.oms.order.domain.Order;
import com.ashokjung.oms.order.domain.OrderStatus;
import com.ashokjung.oms.returns.application.RequestReturn;
import com.ashokjung.oms.returns.domain.ReturnLine;
import com.ashokjung.oms.returns.domain.ReturnRequest;
import com.ashokjung.oms.returns.domain.ReturnStatus;
import com.ashokjung.oms.shared.domain.ConflictException;
import com.ashokjung.oms.shared.domain.ForbiddenException;
import com.ashokjung.oms.shared.domain.Money;
import com.ashokjung.oms.shared.domain.NotFoundException;
import com.ashokjung.oms.shared.messaging.CorrelationContext;
import com.ashokjung.oms.shared.messaging.Envelope;
import com.ashokjung.oms.shipment.domain.TrackingStatus;
import com.ashokjung.oms.support.OmsWorld;
import com.ashokjung.oms.support.OrderBuilder;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The whole workflow across all modules, one scenario per success or failure path. */
class OrderSagaTest {

    private final OmsWorld world = new OmsWorld();

    @BeforeEach
    void stock() {
        world.sell("MUG", "10.00", 5);
        world.sell("PEN", "2.00", 1);
    }

    private Order settled(OrderBuilder builder) {
        Order order = builder.place();
        world.settle();
        return order;
    }

    private Order shipped() {
        Order order = settled(world.order().item("MUG", 2));
        world.fulfilment.pick(OmsWorld.ADMIN, order.id());
        world.fulfilment.dispatch(OmsWorld.ADMIN, order.id(), "DHL", "T-1");
        world.settle();
        return order;
    }

    @Test
    void deliversAnOrder() {
        Order order = settled(world.order().item("MUG", 2));
        assertThat(world.statusOf(order)).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(world.stock("MUG")).isEqualTo(new StockLevel("MUG", 5, 2));

        world.fulfilment.pick(OmsWorld.ADMIN, order.id());
        world.settle();
        assertThat(world.statusOf(order)).isEqualTo(OrderStatus.FULFILLING);
        assertThat(world.gateway.captured).isEmpty();

        world.fulfilment.dispatch(OmsWorld.ADMIN, order.id(), "DHL", "T-1");
        world.settle();
        assertThat(world.statusOf(order)).isEqualTo(OrderStatus.SHIPPED);
        assertThat(world.stock("MUG")).isEqualTo(new StockLevel("MUG", 3, 0));
        assertThat(world.gateway.captured.values()).containsExactly(Money.of("20.00", "EUR"));

        world.shipments.track(OmsWorld.ADMIN, order.id(), TrackingStatus.DELIVERED, "Pune");
        world.settle();
        assertThat(world.statusOf(order)).isEqualTo(OrderStatus.DELIVERED);
        assertThat(world.shipments.tracking(OmsWorld.ALICE, order.id()).events()).hasSize(2);
    }

    @Test
    void rejectsWhenOneItemIsOutOfStockAndHoldsNothing() {
        Order order = settled(world.order().item("MUG", 1).item("PEN", 2));
        assertThat(world.statusOf(order)).isEqualTo(OrderStatus.REJECTED);
        assertThat(world.read(order).closeReason()).contains("OUT_OF_STOCK: PEN");
        assertThat(world.stock("MUG").reserved()).isZero();
        assertThat(world.allPayments()).isEmpty();
    }

    @Test
    void releasesStockWhenThePaymentIsDeclined() {
        Order order = settled(world.order().item("MUG", 2).token("tok_declined"));
        assertThat(world.statusOf(order)).isEqualTo(OrderStatus.REJECTED);
        assertThat(world.read(order).closeReason()).contains("INSUFFICIENT_FUNDS");
        assertThat(world.stock("MUG").available()).isEqualTo(5);
    }

    @Test
    void waitsForConfirmationWhenAsked() {
        Order order = world.order().item("MUG", 1).manualConfirm().place();
        assertThatThrownBy(() -> world.orders.confirm(OmsWorld.ALICE, order.id())).isInstanceOf(ConflictException.class);
        world.settle();
        assertThat(world.statusOf(order)).isEqualTo(OrderStatus.PAYMENT_AUTHORIZED);

        world.orders.confirm(OmsWorld.ALICE, order.id());
        world.orders.confirm(OmsWorld.ALICE, order.id());
        world.settle();
        assertThat(world.statusOf(order)).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(world.sent.stream().filter(StartFulfilment.class::isInstance)).hasSize(1);
    }

    @Test
    void cancellationBeforeConfirmationGivesEverythingBack() {
        Order order = settled(world.order().item("MUG", 2).manualConfirm());
        assertThat(world.gateway.authorized).hasSize(1);
        world.orders.cancel(OmsWorld.ALICE, order.id(), "changed my mind");
        world.settle();
        assertThat(world.statusOf(order)).isEqualTo(OrderStatus.CANCELLED);
        assertThat(world.stock("MUG").available()).isEqualTo(5);
        assertThat(world.gateway.authorized).isEmpty();
        assertThatThrownBy(() -> world.orders.confirm(OmsWorld.ALICE, order.id())).isInstanceOf(ConflictException.class);
    }

    @Test
    void cancellationAfterConfirmationStopsTheWarehouseFirst() {
        Order order = settled(world.order().item("MUG", 2));
        assertThat(world.orders.cancel(OmsWorld.ALICE, order.id(), "late").status()).isEqualTo(OrderStatus.CANCELLING);
        assertThat(world.stock("MUG").reserved()).isEqualTo(2);
        world.settle();
        assertThat(world.statusOf(order)).isEqualTo(OrderStatus.CANCELLED);
        assertThat(world.read(order).closeReason()).isEqualTo("late");
        assertThat(world.stock("MUG").reserved()).isZero();
        assertThat(world.gateway.authorized).isEmpty();
    }

    @Test
    void anOrderThatLeftBeforeTheCancellationArrivedIsShippedAndPaid() {
        Order order = settled(world.order().item("MUG", 2));
        world.fulfilment.pick(OmsWorld.ADMIN, order.id());
        world.settle();
        world.orders.cancel(OmsWorld.ALICE, order.id(), "late");
        world.fulfilment.dispatch(OmsWorld.ADMIN, order.id(), "DHL", "T-1");
        world.settle();
        assertThat(world.statusOf(order)).isEqualTo(OrderStatus.SHIPPED);
        assertThat(world.read(order).closeReason()).isNull();
        assertThat(world.gateway.captured).hasSize(1);
        assertThatThrownBy(() -> world.orders.cancel(OmsWorld.ALICE, order.id(), "x")).isInstanceOf(ConflictException.class);
    }

    @Test
    void aWarehouseFailureCancelsTheOrder() {
        Order order = settled(world.order().item("MUG", 2));
        world.fulfilment.fail(OmsWorld.ADMIN, order.id(), "damaged");
        world.settle();
        assertThat(world.statusOf(order)).isEqualTo(OrderStatus.CANCELLED);
        assertThat(world.read(order).closeReason()).isEqualTo("FULFILMENT_FAILED: damaged");
        assertThat(world.stock("MUG").reserved()).isZero();
        assertThat(world.gateway.authorized).isEmpty();
    }

    @Test
    void cancelsOrdersThatAreStuckOrNeverConfirmed() {
        Order stuck = world.order().item("MUG", 1).place();
        Order unconfirmed = world.order().item("MUG", 1).manualConfirm().place();
        world.relay();
        world.queue.removeIf(d -> d.envelope().payload().orderId().equals(stuck.id()));
        while (!world.queue.isEmpty()) {
            world.handle(world.queue.removeFirst());
            world.relay();
        }
        world.clock.advance(Duration.ofMinutes(16));
        assertThat(world.timeouts.sweep((id, e) -> { })).containsExactly(stuck.id());
        world.clock.advance(Duration.ofMinutes(15));
        assertThat(world.timeouts.sweep((id, e) -> { })).containsExactly(unconfirmed.id());
        world.settle();
        assertThat(world.read(stuck).closeReason()).isEqualTo("TIMEOUT");
        assertThat(world.statusOf(unconfirmed)).isEqualTo(OrderStatus.CANCELLED);
        assertThat(world.stock("MUG").reserved()).isZero();
        assertThat(world.gateway.authorized).isEmpty();
    }

    @Test
    void repeatsLostWarehouseCommands() {
        Order order = settled(world.order().item("MUG", 1));
        world.clock.advance(Duration.ofMinutes(16));
        assertThat(world.timeouts.sweep((id, e) -> { })).isEmpty();
        world.settle();
        assertThat(world.statusOf(order)).isEqualTo(OrderStatus.CONFIRMED);
        world.orders.cancel(OmsWorld.ALICE, order.id(), "x");
        world.relay();
        world.queue.clear();
        world.clock.advance(Duration.ofMinutes(16));
        world.timeouts.sweep((id, e) -> { });
        world.settle();
        assertThat(world.statusOf(order)).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void processesADuplicateMessageOnce() {
        world.order().item("MUG", 1).place();
        world.relay();
        OmsWorld.Delivery reserve = world.queue.getFirst();
        world.handle(reserve);
        world.handle(reserve);
        world.settle();
        assertThat(world.stock("MUG").reserved()).isEqualTo(1);
        assertThat(world.sent.stream().filter(StockReserved.class::isInstance)).hasSize(1);
    }

    @Test
    void keepsTheCorrelationIdAndRecordsTheCause() {
        List<Envelope> seen = new ArrayList<>();
        CorrelationContext.runWith("request-42", null, () -> world.order().item("MUG", 1).place());
        world.relay();
        while (!world.queue.isEmpty()) {
            OmsWorld.Delivery next = world.queue.removeFirst();
            seen.add(next.envelope());
            world.handle(next);
            world.relay();
        }
        assertThat(seen).extracting(Envelope::correlationId).containsOnly("request-42");
        assertThat(seen.get(0).causationId()).isNull();
        assertThat(seen.get(1).causationId()).isEqualTo(seen.get(0).messageId().toString());
    }

    @Test
    void refundsReturnedGoodsAndRestocksThem() {
        Order order = shipped();
        RequestReturn request = new RequestReturn(order.id(), List.of(new ReturnLine("MUG", 1)), "too big");
        assertThatThrownBy(() -> world.returns.request(OmsWorld.ALICE, request, "return-1")).isInstanceOf(ConflictException.class);
        world.shipments.track(OmsWorld.ADMIN, order.id(), TrackingStatus.DELIVERED, "Pune");
        world.settle();

        ReturnRequest created = world.returns.request(OmsWorld.ALICE, request, "return-1");
        assertThat(world.returns.request(OmsWorld.ALICE, request, "return-1").id()).isEqualTo(created.id());
        assertThatThrownBy(() -> world.returns.receive(OmsWorld.ADMIN, created.id())).isInstanceOf(ConflictException.class);
        world.returns.approve(OmsWorld.ADMIN, created.id());
        world.returns.receive(OmsWorld.ADMIN, created.id());
        world.settle();

        assertThat(world.returns.get(OmsWorld.ALICE, created.id()).status()).isEqualTo(ReturnStatus.REFUNDED);
        assertThat(world.gateway.refunds.values()).containsExactly(Money.of("10.00", "EUR"));
        assertThat(world.stock("MUG").onHand()).isEqualTo(4);
        assertThat(world.payments.get(OmsWorld.ADMIN, order.id()).refundedOrPending()).isEqualTo(Money.of("10.00", "EUR"));
        assertThatThrownBy(() -> world.returns.get(OmsWorld.BOB, created.id())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> world.returns.request(OmsWorld.BOB, request, "return-2")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void aRejectedReturnRefundsNothing() {
        Order order = shipped();
        world.shipments.track(OmsWorld.ADMIN, order.id(), TrackingStatus.DELIVERED, "Pune");
        world.settle();
        ReturnRequest created = world.returns.request(OmsWorld.ALICE,
                new RequestReturn(order.id(), List.of(new ReturnLine("MUG", 1)), "used"), "return-1");
        world.returns.reject(OmsWorld.ADMIN, created.id());
        world.settle();
        assertThat(world.gateway.refunds).isEmpty();
        assertThatThrownBy(() -> world.returns.approve(OmsWorld.ALICE, created.id())).isInstanceOf(ForbiddenException.class);
    }
}
