package com.ashokjung.oms.customer.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ashokjung.oms.shared.application.PageQuery;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.ConflictException;
import com.ashokjung.oms.shared.domain.ForbiddenException;
import com.ashokjung.oms.shared.domain.NotFoundException;
import com.ashokjung.oms.support.OmsWorld;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CustomerAndProductServiceTest {

    private final OmsWorld world = new OmsWorld();

    @Test
    void aLoginHasOneProfileThatOthersCannotRead() {
        UUID alice = world.customers.requireActive("alice").id();
        assertThatThrownBy(() -> world.customers.register(OmsWorld.ALICE, "Again", "a@example.com")).isInstanceOf(ConflictException.class);
        assertThat(world.customers.get(OmsWorld.ALICE, alice).email()).isEqualTo("alice@example.com");
        assertThat(world.customers.get(OmsWorld.ADMIN, alice).name()).isEqualTo("Alice");
        assertThatThrownBy(() -> world.customers.get(OmsWorld.BOB, alice)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> world.customers.deactivate(OmsWorld.ALICE, alice)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void managesProducts() {
        world.products.create(OmsWorld.ADMIN, "MUG", "Mug", "White");
        assertThatThrownBy(() -> world.products.create(OmsWorld.ADMIN, "MUG", "Mug", "")).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> world.products.create(OmsWorld.ADMIN, "mug!", "Mug", "")).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> world.products.create(OmsWorld.ALICE, "CUP", "Cup", "")).isInstanceOf(ForbiddenException.class);
        assertThat(world.products.update(OmsWorld.ADMIN, "MUG", "Mug", "Blue").description()).isEqualTo("Blue");
        assertThat(world.products.list(new PageQuery(0, 10, "name", false)).items()).hasSize(1);
        world.products.withdraw(OmsWorld.ADMIN, "MUG");
        assertThat(world.products.list(new PageQuery(0, 10, "name", false)).items()).isEmpty();
        assertThat(world.products.get("MUG").active()).isFalse();
        assertThatThrownBy(() -> world.products.get("GHOST")).isInstanceOf(NotFoundException.class);
    }
}
