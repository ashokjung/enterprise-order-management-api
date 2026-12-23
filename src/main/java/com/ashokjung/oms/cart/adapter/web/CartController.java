package com.ashokjung.oms.cart.adapter.web;

import com.ashokjung.oms.cart.application.CartService;
import com.ashokjung.oms.platform.web.CurrentActor;
import com.ashokjung.oms.pricing.api.Quote;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cart")
@Tag(name = "Cart", description = "The signed-in customer's own cart. Order it with POST /api/v1/orders without items.")
class CartController {

    record QuantityRequest(@Min(0) @Max(999) int quantity) {
    }

    record CartResponse(Map<String, Integer> items) {
    }

    private final CartService carts;
    private final CurrentActor actor;

    CartController(CartService carts, CurrentActor actor) {
        this.carts = carts;
        this.actor = actor;
    }

    @GetMapping
    CartResponse view() {
        return new CartResponse(carts.view(actor.get()));
    }

    @PutMapping("/items/{sku}")
    @Operation(summary = "Set the quantity of an item; 0 removes it")
    CartResponse put(@PathVariable String sku, @Valid @RequestBody QuantityRequest request) {
        return new CartResponse(carts.putItem(actor.get(), sku, request.quantity()));
    }

    @GetMapping("/quote")
    Quote quote(@RequestParam(defaultValue = "EUR") String currency, @RequestParam(required = false) String discountCode) {
        return carts.quote(actor.get(), currency, discountCode);
    }
}
