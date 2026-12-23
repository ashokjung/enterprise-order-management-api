package com.ashokjung.oms.order.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.ConflictException;
import com.ashokjung.oms.shared.domain.Money;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class OrderTest {

    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");

    private static Order newOrder() {
        Money total = Money.of("20.00", "EUR");
        return Order.place(UUID.randomUUID(), UUID.randomUUID(), List.of(new OrderLine("MUG", "Mug", 2, Money.of("10.00", "EUR"))),
                new OrderAmounts(total, Money.zero("EUR"), total, null), "tok_visa", true, NOW);
    }

    private static Order orderIn(OrderStatus status) {
        Order o = newOrder();
        return new Order(o.id(), o.customerId(), o.lines(), o.amounts(), o.paymentToken(), true, status, null, NOW, NOW, null, 0);
    }

    @Test
    void walksTheHappyPath() {
        Order order = newOrder();
        order.stockReserved(NOW);
        order.paymentAuthorized(NOW);
        order.confirm(NOW);
        order.fulfilmentStarted(NOW);
        order.shipped(NOW);
        order.delivered(NOW, NOW);
        assertThat(order.status()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(order.deliveredAt()).isEqualTo(NOW);
    }

    @Test
    void refusesToSkipSteps() {
        assertThatThrownBy(() -> newOrder().confirm(NOW)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> newOrder().shipped(NOW)).isInstanceOf(ConflictException.class);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"PENDING", "INVENTORY_RESERVED", "PAYMENT_AUTHORIZED"})
    void cancelsAtOnceBeforeConfirmation(OrderStatus status) {
        Order order = orderIn(status);
        assertThat(order.cancel("changed my mind", NOW)).isEqualTo(Cancellation.DONE);
        assertThat(order.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.closeReason()).isEqualTo("changed my mind");
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"CONFIRMED", "FULFILLING"})
    void waitsForTheWarehouseAfterConfirmation(OrderStatus status) {
        Order order = orderIn(status);
        assertThat(order.cancel("too late?", NOW)).isEqualTo(Cancellation.WAITING_FOR_WAREHOUSE);
        assertThat(order.cancel("again", NOW)).isEqualTo(Cancellation.ALREADY_REQUESTED);
        assertThat(order.status()).isEqualTo(OrderStatus.CANCELLING);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"SHIPPED", "DELIVERED", "REJECTED"})
    void refusesToCancelWhenItIsTooLate(OrderStatus status) {
        assertThatThrownBy(() -> orderIn(status).cancel("no", NOW)).isInstanceOf(ConflictException.class);
    }

    @Test
    void finalStatesHaveNoWayOut() {
        assertThat(OrderStatus.DELIVERED.next()).isEmpty();
        assertThat(OrderStatus.CANCELLED.next()).isEmpty();
        assertThat(OrderStatus.REJECTED.next()).isEmpty();
    }

    @Test
    void checksItsAmounts() {
        Money ten = Money.of("10.00", "EUR");
        Money none = Money.zero("EUR");
        assertThatThrownBy(() -> new OrderAmounts(ten, none, Money.of("9.00", "EUR"), null)).isInstanceOf(BusinessRuleException.class);
        OrderAmounts amounts = new OrderAmounts(ten, none, ten, null);
        assertThatThrownBy(() -> Order.place(UUID.randomUUID(), UUID.randomUUID(), List.of(), amounts, "tok_visa", true, NOW))
                .isInstanceOf(BusinessRuleException.class);
        List<OrderLine> wrong = List.of(new OrderLine("MUG", "Mug", 3, ten));
        assertThatThrownBy(() -> Order.place(UUID.randomUUID(), UUID.randomUUID(), wrong, amounts, "tok_visa", true, NOW))
                .isInstanceOf(BusinessRuleException.class);
        List<OrderLine> free = List.of(new OrderLine("MUG", "Mug", 1, ten));
        OrderAmounts nothing = new OrderAmounts(ten, ten, none, "ALL");
        assertThatThrownBy(() -> Order.place(UUID.randomUUID(), UUID.randomUUID(), free, nothing, "tok_visa", true, NOW))
                .isInstanceOf(BusinessRuleException.class);
    }
}
