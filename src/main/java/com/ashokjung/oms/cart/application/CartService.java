package com.ashokjung.oms.cart.application;

import com.ashokjung.oms.cart.api.CartAccess;
import com.ashokjung.oms.cart.domain.Cart;
import com.ashokjung.oms.customer.api.CustomerDirectory;
import com.ashokjung.oms.pricing.api.PriceQuoter;
import com.ashokjung.oms.pricing.api.Quote;
import com.ashokjung.oms.pricing.api.QuoteLine;
import com.ashokjung.oms.product.api.ProductCatalog;
import com.ashokjung.oms.shared.application.Actor;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class CartService implements CartAccess {

    private final CartRepository carts;
    private final CustomerDirectory customers;
    private final ProductCatalog catalog;
    private final PriceQuoter quoter;
    private final TransactionRunner transactions;

    public CartService(CartRepository carts, CustomerDirectory customers, ProductCatalog catalog, PriceQuoter quoter,
                       TransactionRunner transactions) {
        this.carts = carts;
        this.customers = customers;
        this.catalog = catalog;
        this.quoter = quoter;
        this.transactions = transactions;
    }

    public Map<String, Integer> view(Actor actor) {
        return transactions.call(() -> load(customers.requireActive(actor.subject()).id()).items());
    }

    public Map<String, Integer> putItem(Actor actor, String sku, int quantity) {
        return transactions.call(() -> {
            Cart cart = load(customers.requireActive(actor.subject()).id());
            if (quantity > 0 && !catalog.findSellable(Set.of(sku)).containsKey(sku)) {
                throw new BusinessRuleException("product-not-sellable", "Not available for sale: " + sku);
            }
            cart.put(sku, quantity);
            carts.save(cart);
            return cart.items();
        });
    }

    public Quote quote(Actor actor, String currency, String discountCode) {
        return transactions.call(() ->
                quoter.quote(currency, load(customers.requireActive(actor.subject()).id()).lines(), discountCode));
    }

    @Override
    public List<QuoteLine> checkOut(UUID customerId) {
        return transactions.call(() -> {
            Cart cart = load(customerId);
            if (cart.isEmpty()) {
                throw new BusinessRuleException("cart-empty", "The cart is empty");
            }
            List<QuoteLine> lines = cart.lines();
            cart.clear();
            carts.save(cart);
            return lines;
        });
    }

    private Cart load(UUID customerId) {
        return carts.find(customerId).orElseGet(() -> new Cart(customerId, Map.of()));
    }
}
