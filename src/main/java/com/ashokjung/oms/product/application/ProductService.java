package com.ashokjung.oms.product.application;

import com.ashokjung.oms.product.api.ProductCatalog;
import com.ashokjung.oms.product.api.ProductView;
import com.ashokjung.oms.product.domain.Product;
import com.ashokjung.oms.shared.application.Actor;
import com.ashokjung.oms.shared.application.PageQuery;
import com.ashokjung.oms.shared.application.PageResult;
import com.ashokjung.oms.shared.application.Role;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.domain.ConflictException;
import com.ashokjung.oms.shared.domain.NotFoundException;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

public class ProductService implements ProductCatalog {

    private final ProductRepository products;
    private final TransactionRunner transactions;

    public ProductService(ProductRepository products, TransactionRunner transactions) {
        this.products = products;
        this.transactions = transactions;
    }

    public ProductView create(Actor actor, String sku, String name, String description) {
        actor.requireAny(Role.ADMIN);
        return transactions.call(() -> {
            if (products.findBySku(sku).isPresent()) {
                throw new ConflictException("product-exists", "Product " + sku + " already exists");
            }
            Product product = Product.create(sku, name, description);
            products.save(product);
            return product.view();
        });
    }

    public ProductView update(Actor actor, String sku, String name, String description) {
        actor.requireAny(Role.ADMIN);
        return change(sku, product -> product.describe(name, description));
    }

    public ProductView withdraw(Actor actor, String sku) {
        actor.requireAny(Role.ADMIN);
        return change(sku, Product::withdraw);
    }

    public ProductView get(String sku) {
        return transactions.call(() -> load(sku).view());
    }

    public PageResult<ProductView> list(PageQuery query) {
        return transactions.call(() -> products.findActive(query).map(Product::view));
    }

    @Override
    public Map<String, ProductView> findSellable(Set<String> skus) {
        return transactions.call(() -> products.findAllBySku(skus).stream()
                .map(Product::view)
                .filter(ProductView::active)
                .collect(Collectors.toMap(ProductView::sku, Function.identity())));
    }

    private ProductView change(String sku, Consumer<Product> change) {
        return transactions.call(() -> {
            Product product = load(sku);
            change.accept(product);
            products.save(product);
            return product.view();
        });
    }

    private Product load(String sku) {
        return products.findBySku(sku).orElseThrow(() -> new NotFoundException("Product", sku));
    }
}
