package com.ashokjung.oms.cart.domain;

import com.ashokjung.oms.pricing.api.QuoteLine;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;

/** One open cart per customer. Holds quantities only: prices are quoted when the cart is viewed or ordered. */
public final class Cart {

    public static final int MAX_LINES = 50;
    public static final int MAX_QUANTITY = 999;

    private final UUID customerId;
    private final SortedMap<String, Integer> items;

    public Cart(UUID customerId, Map<String, Integer> items) {
        this.customerId = customerId;
        this.items = new TreeMap<>(items);
    }

    /** Sets the quantity of one item; zero removes it. */
    public void put(String sku, int quantity) {
        if (quantity < 0 || quantity > MAX_QUANTITY) {
            throw new BusinessRuleException("invalid-quantity", "Quantity must be between 0 and " + MAX_QUANTITY);
        }
        if (quantity == 0) {
            items.remove(sku);
            return;
        }
        if (!items.containsKey(sku) && items.size() >= MAX_LINES) {
            throw new BusinessRuleException("cart-full", "A cart holds at most " + MAX_LINES + " different items");
        }
        items.put(sku, quantity);
    }

    public void clear() {
        items.clear();
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public UUID customerId() {
        return customerId;
    }

    public Map<String, Integer> items() {
        return Collections.unmodifiableMap(items);
    }

    public List<QuoteLine> lines() {
        return items.entrySet().stream().map(e -> new QuoteLine(e.getKey(), e.getValue())).toList();
    }
}
