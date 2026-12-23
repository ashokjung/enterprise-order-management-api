package com.ashokjung.oms.cart.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ashokjung.oms.cart.domain.Cart;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.Money;
import com.ashokjung.oms.support.OmsWorld;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CartServiceTest {

    private final OmsWorld world = new OmsWorld();

    @BeforeEach
    void catalogue() {
        world.sell("MUG", "10.00", 0);
    }

    @Test
    void setsAndRemovesItems() {
        world.carts.putItem(OmsWorld.ALICE, "MUG", 3);
        assertThat(world.carts.putItem(OmsWorld.ALICE, "MUG", 2)).containsEntry("MUG", 2);
        assertThat(world.carts.quote(OmsWorld.ALICE, "EUR", null).total()).isEqualTo(Money.of("20.00", "EUR"));
        assertThat(world.carts.view(OmsWorld.BOB)).isEmpty();
        assertThat(world.carts.putItem(OmsWorld.ALICE, "MUG", 0)).isEmpty();
    }

    @Test
    void refusesUnknownProductsAndBadQuantities() {
        assertThatThrownBy(() -> world.carts.putItem(OmsWorld.ALICE, "GHOST", 1)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> world.carts.putItem(OmsWorld.ALICE, "MUG", 1000)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void limitsTheNumberOfDifferentItems() {
        Cart cart = new Cart(UUID.randomUUID(), Map.of());
        IntStream.range(0, Cart.MAX_LINES).forEach(i -> cart.put("SKU-" + i, 1));
        assertThatThrownBy(() -> cart.put("ONE-MORE", 1)).isInstanceOf(BusinessRuleException.class);
    }
}
