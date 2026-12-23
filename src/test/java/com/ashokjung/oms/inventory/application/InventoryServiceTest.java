package com.ashokjung.oms.inventory.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ashokjung.oms.inventory.api.ReserveStock;
import com.ashokjung.oms.inventory.api.StockLine;
import com.ashokjung.oms.inventory.domain.StockLevel;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.ForbiddenException;
import com.ashokjung.oms.shared.domain.NotFoundException;
import com.ashokjung.oms.support.OmsWorld;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InventoryServiceTest {

    private final OmsWorld world = new OmsWorld();

    @Test
    void adjustsStockButNeverBelowReservations() {
        world.inventory.adjust(OmsWorld.ADMIN, "MUG", 5);
        world.inventory.reserve(new ReserveStock(UUID.randomUUID(), List.of(new StockLine("MUG", 4))));
        assertThatThrownBy(() -> world.inventory.adjust(OmsWorld.ADMIN, "MUG", -2)).isInstanceOf(BusinessRuleException.class);
        assertThat(world.inventory.adjust(OmsWorld.ADMIN, "MUG", -1).available()).isZero();
        assertThat(world.inventory.get(OmsWorld.ADMIN, "MUG").onHand()).isEqualTo(4);
        assertThatThrownBy(() -> world.inventory.get(OmsWorld.ALICE, "MUG")).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> world.inventory.get(OmsWorld.ADMIN, "GHOST")).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> new StockLevel("MUG", 1, 2)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void releaseAndCommitAreIdempotentAndExcludeEachOther() {
        UUID order = UUID.randomUUID();
        world.inventory.adjust(OmsWorld.ADMIN, "MUG", 5);
        world.inventory.release(order);
        ReserveStock command = new ReserveStock(order, List.of(new StockLine("MUG", 2)));
        world.inventory.reserve(command);
        world.inventory.reserve(command);
        world.inventory.commit(order);
        world.inventory.commit(order);
        world.inventory.release(order);
        assertThat(world.stock("MUG")).isEqualTo(new StockLevel("MUG", 3, 0));
    }
}
