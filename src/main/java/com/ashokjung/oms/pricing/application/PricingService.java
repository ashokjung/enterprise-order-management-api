package com.ashokjung.oms.pricing.application;

import com.ashokjung.oms.pricing.api.PriceQuoter;
import com.ashokjung.oms.pricing.api.PricedLine;
import com.ashokjung.oms.pricing.api.Quote;
import com.ashokjung.oms.pricing.api.QuoteLine;
import com.ashokjung.oms.pricing.domain.Discount;
import com.ashokjung.oms.product.api.ProductCatalog;
import com.ashokjung.oms.product.api.ProductView;
import com.ashokjung.oms.shared.application.Actor;
import com.ashokjung.oms.shared.application.Role;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.ConflictException;
import com.ashokjung.oms.shared.domain.Money;
import com.ashokjung.oms.shared.domain.NotFoundException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

public class PricingService implements PriceQuoter {

    private final PriceRepository prices;
    private final ProductCatalog catalog;
    private final TransactionRunner transactions;
    private final Clock clock;

    public PricingService(PriceRepository prices, ProductCatalog catalog, TransactionRunner transactions, Clock clock) {
        this.prices = prices;
        this.catalog = catalog;
        this.transactions = transactions;
        this.clock = clock;
    }

    public void setPrice(Actor actor, String sku, Money price) {
        actor.requireAny(Role.FINANCE_ADMIN, Role.ADMIN);
        if (!price.positive()) {
            throw new BusinessRuleException("invalid-price", "A price must be more than zero");
        }
        transactions.run(() -> {
            requireSellable(Set.of(sku));
            prices.savePrice(sku, price);
        });
    }

    public Money getPrice(String sku, String currency) {
        return transactions.call(() -> Optional.ofNullable(prices.findPrices(currency, Set.of(sku)).get(sku))
                .orElseThrow(() -> new NotFoundException("Price", sku + "/" + currency)));
    }

    public void createDiscount(Actor actor, Discount discount) {
        actor.requireAny(Role.FINANCE_ADMIN, Role.ADMIN);
        transactions.run(() -> {
            if (prices.findDiscount(discount.code()).isPresent()) {
                throw new ConflictException("discount-exists", "Discount " + discount.code() + " already exists");
            }
            prices.saveDiscount(discount);
        });
    }

    @Override
    public Quote quote(String currency, List<QuoteLine> requested, String discountCode) {
        Map<String, Integer> quantities = merge(requested);
        return transactions.call(() -> {
            Map<String, ProductView> products = requireSellable(quantities.keySet());
            Map<String, Money> unitPrices = prices.findPrices(currency, quantities.keySet());
            List<PricedLine> lines = quantities.entrySet().stream().map(entry -> {
                Money unit = unitPrices.get(entry.getKey());
                if (unit == null) {
                    throw new BusinessRuleException("price-missing", entry.getKey() + " has no price in " + currency);
                }
                String name = products.get(entry.getKey()).name();
                return new PricedLine(entry.getKey(), name, entry.getValue(), unit, unit.times(entry.getValue()));
            }).toList();
            Money subtotal = lines.stream().map(PricedLine::lineTotal).reduce(Money.zero(currency), Money::plus);
            Money discount = discountCode == null ? Money.zero(currency) : discountFor(discountCode, subtotal);
            return new Quote(lines, subtotal, discount, subtotal.minus(discount), discountCode);
        });
    }

    private Money discountFor(String code, Money subtotal) {
        return prices.findDiscount(code)
                .orElseThrow(() -> new BusinessRuleException("discount-unknown", "Discount " + code + " does not exist"))
                .amountFor(subtotal, clock.instant());
    }

    /** Same SKU twice becomes one line; sorted so that results and lock order are stable. */
    private static Map<String, Integer> merge(List<QuoteLine> requested) {
        if (requested.isEmpty()) {
            throw new BusinessRuleException("no-items", "At least one item is needed");
        }
        Map<String, Integer> merged = new TreeMap<>();
        for (QuoteLine line : requested) {
            if (line.quantity() < 1) {
                throw new BusinessRuleException("invalid-quantity", "Quantity must be at least 1");
            }
            merged.merge(line.sku(), line.quantity(), Math::addExact);
        }
        return merged;
    }

    private Map<String, ProductView> requireSellable(Set<String> skus) {
        Map<String, ProductView> found = catalog.findSellable(skus);
        List<String> missing = skus.stream().filter(sku -> !found.containsKey(sku)).sorted().toList();
        if (!missing.isEmpty()) {
            throw new BusinessRuleException("product-not-sellable", "Not available for sale: " + String.join(", ", missing));
        }
        return found;
    }
}
