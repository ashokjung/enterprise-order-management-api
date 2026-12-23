package com.ashokjung.oms.inventory.adapter.web;

import com.ashokjung.oms.inventory.application.InventoryService;
import com.ashokjung.oms.inventory.domain.StockLevel;
import com.ashokjung.oms.platform.web.CurrentActor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory")
@Tag(name = "Inventory")
class InventoryController {

    record AdjustmentRequest(@Min(-1_000_000) @Max(1_000_000) int delta) {
    }

    record StockResponse(String sku, int onHand, int reserved, int available) {

        static StockResponse of(StockLevel s) {
            return new StockResponse(s.sku(), s.onHand(), s.reserved(), s.available());
        }
    }

    private final InventoryService inventory;
    private final CurrentActor actor;

    InventoryController(InventoryService inventory, CurrentActor actor) {
        this.inventory = inventory;
        this.actor = actor;
    }

    @GetMapping("/{sku}")
    StockResponse get(@PathVariable String sku) {
        return StockResponse.of(inventory.get(actor.get(), sku));
    }

    @PostMapping("/{sku}/adjustments")
    @Operation(summary = "Add stock, or remove it with a negative delta")
    StockResponse adjust(@PathVariable String sku, @Valid @RequestBody AdjustmentRequest request) {
        return StockResponse.of(inventory.adjust(actor.get(), sku, request.delta()));
    }
}
