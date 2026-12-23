package com.ashokjung.oms.order.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ashokjung.oms.order.domain.Order;
import com.ashokjung.oms.shared.application.Actor;
import com.ashokjung.oms.shared.application.PageQuery;
import com.ashokjung.oms.shared.application.Role;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.Money;
import com.ashokjung.oms.shared.domain.NotFoundException;
import com.ashokjung.oms.support.OmsWorld;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OrderServiceTest {

    private final OmsWorld world = new OmsWorld();

    @BeforeEach
    void stock() {
        world.sell("MUG", "10.00", 50);
        world.sell("PEN", "2.00", 50);
    }

    @Test
    void repeatingARequestReturnsTheSameOrder() {
        Order first = world.order().item("MUG", 1).key("key-00001").place();
        Order second = world.order().item("MUG", 1).key("key-00001").place();
        assertThat(second.id()).isEqualTo(first.id());
        assertThatThrownBy(() -> world.order().item("MUG", 2).key("key-00001").place())
                .isInstanceOfSatisfying(BusinessRuleException.class, e -> assertThat(e.code()).isEqualTo("idempotency-key-reused"));
        assertThat(world.order().by(OmsWorld.BOB).item("MUG", 1).key("key-00001").place().id()).isNotEqualTo(first.id());
        assertThatThrownBy(() -> world.order().item("MUG", 1).key("short").place()).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void ordersTheCartAndEmptiesIt() {
        world.carts.putItem(OmsWorld.ALICE, "MUG", 2);
        world.carts.putItem(OmsWorld.ALICE, "PEN", 1);
        Order order = world.order().place();
        assertThat(order.amounts().total()).isEqualTo(Money.of("22.00", "EUR"));
        assertThat(world.carts.view(OmsWorld.ALICE)).isEmpty();
        assertThatThrownBy(() -> world.order().place()).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void keepsTheCartWhenTheOrderFails() {
        world.carts.putItem(OmsWorld.ALICE, "MUG", 2);
        assertThatThrownBy(() -> world.order().discount("NOPE").place()).isInstanceOf(BusinessRuleException.class);
        assertThat(world.carts.view(OmsWorld.ALICE)).containsEntry("MUG", 2);
    }

    @Test
    void laterPriceChangesDoNotTouchAnExistingOrder() {
        Order order = world.order().item("MUG", 1).place();
        world.pricing.setPrice(OmsWorld.ADMIN, "MUG", Money.of("99.00", "EUR"));
        assertThat(world.read(order).amounts().total()).isEqualTo(Money.of("10.00", "EUR"));
    }

    @Test
    void customersCannotSeeOrChangeOrdersOfOthers() {
        UUID id = world.order().item("MUG", 1).place().id();
        assertThatThrownBy(() -> world.orders.get(OmsWorld.BOB, id)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> world.orders.cancel(OmsWorld.BOB, id, "x")).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> world.orders.confirm(OmsWorld.BOB, id)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> world.shipments.tracking(OmsWorld.BOB, id)).isInstanceOf(NotFoundException.class);
        assertThat(world.orders.get(OmsWorld.ALICE, id).id()).isEqualTo(id);
    }

    @Test
    void aCustomerFilterCannotRevealOrdersOfOthers() {
        Order order = world.order().item("MUG", 1).place();
        PageQuery page = new PageQuery(0, 20, "createdAt", true);
        OrderFilter alices = new OrderFilter(order.customerId(), null, null, null);
        assertThat(world.orders.search(OmsWorld.BOB, alices, page).items()).isEmpty();
        assertThat(world.orders.search(OmsWorld.ALICE, alices, page).items()).hasSize(1);
        assertThat(world.orders.search(OmsWorld.ADMIN, alices, page).totalItems()).isEqualTo(1);
    }

    @Test
    void refusesUnknownSortFieldsAndHugePages() {
        OrderFilter all = new OrderFilter(null, null, null, null);
        assertThatThrownBy(() -> world.orders.search(OmsWorld.ADMIN, all, new PageQuery(0, 20, "paymentToken", true)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> new PageQuery(0, 101, "createdAt", true)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void needsAnActiveCustomerProfile() {
        Actor stranger = new Actor("carol", Set.of(Role.CUSTOMER));
        assertThatThrownBy(() -> world.order().by(stranger).item("MUG", 1).place()).isInstanceOf(BusinessRuleException.class);
        UUID bob = world.customers.requireActive("bob").id();
        world.customers.deactivate(OmsWorld.ADMIN, bob);
        assertThatThrownBy(() -> world.order().by(OmsWorld.BOB).item("MUG", 1).place()).isInstanceOf(BusinessRuleException.class);
    }
}
