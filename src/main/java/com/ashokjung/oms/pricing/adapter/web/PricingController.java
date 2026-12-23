package com.ashokjung.oms.pricing.adapter.web;

import com.ashokjung.oms.platform.web.CurrentActor;
import com.ashokjung.oms.pricing.api.Quote;
import com.ashokjung.oms.pricing.api.QuoteLine;
import com.ashokjung.oms.pricing.application.PricingService;
import com.ashokjung.oms.pricing.domain.Discount;
import com.ashokjung.oms.shared.domain.Money;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Pricing")
class PricingController {

    record PriceRequest(
            @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) @Schema(example = "12.50") BigDecimal amount,
            @NotNull @jakarta.validation.constraints.Pattern(regexp = "[A-Z]{3}") @Schema(example = "EUR") String currency) {
    }

    record DiscountRequest(
            @NotNull @jakarta.validation.constraints.Pattern(regexp = "[A-Z0-9-]{3,40}") String code,
            @NotNull @DecimalMin("0.01") @Digits(integer = 3, fraction = 2) BigDecimal percentage,
            @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal minimumSubtotal,
            @NotNull @jakarta.validation.constraints.Pattern(regexp = "[A-Z]{3}") String currency,
            @NotNull Instant validFrom,
            @NotNull Instant validUntil) {
    }

    record QuoteItem(@NotBlank String sku, @Min(1) @Max(999) int quantity) {
    }

    record QuoteRequest(
            @NotNull @jakarta.validation.constraints.Pattern(regexp = "[A-Z]{3}") String currency,
            @NotEmpty @Size(max = 50) List<@Valid QuoteItem> items,
            @Size(max = 40) String discountCode) {
    }

    private final PricingService pricing;
    private final CurrentActor actor;

    PricingController(PricingService pricing, CurrentActor actor) {
        this.pricing = pricing;
        this.actor = actor;
    }

    @GetMapping("/prices/{sku}")
    Money price(@PathVariable String sku, @RequestParam(defaultValue = "EUR") String currency) {
        return pricing.getPrice(sku, currency);
    }

    @PutMapping("/prices/{sku}")
    Money setPrice(@PathVariable String sku, @Valid @RequestBody PriceRequest request) {
        Money price = new Money(request.amount(), request.currency());
        pricing.setPrice(actor.get(), sku, price);
        return price;
    }

    @PostMapping("/discounts")
    @ResponseStatus(HttpStatus.CREATED)
    Discount createDiscount(@Valid @RequestBody DiscountRequest r) {
        Discount discount = new Discount(r.code(), r.percentage(), new Money(r.minimumSubtotal(), r.currency()),
                r.validFrom(), r.validUntil());
        pricing.createDiscount(actor.get(), discount);
        return discount;
    }

    @PostMapping("/price-quotes")
    @Operation(summary = "Calculate a price without ordering")
    Quote quote(@Valid @RequestBody QuoteRequest r) {
        return pricing.quote(r.currency(), r.items().stream().map(i -> new QuoteLine(i.sku(), i.quantity())).toList(), r.discountCode());
    }
}
