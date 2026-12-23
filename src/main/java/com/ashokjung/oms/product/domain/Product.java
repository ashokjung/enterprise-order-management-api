package com.ashokjung.oms.product.domain;

import com.ashokjung.oms.product.api.ProductView;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import java.util.regex.Pattern;

/** Catalogue entry. Holds no price and no stock: both change on their own schedule and belong to other modules. */
public final class Product {

    private static final Pattern SKU = Pattern.compile("[A-Z0-9][A-Z0-9-]{1,39}");

    private final String sku;
    private String name;
    private String description;
    private boolean active;

    public Product(String sku, String name, String description, boolean active) {
        this.sku = sku;
        this.name = name;
        this.description = description;
        this.active = active;
    }

    public static Product create(String sku, String name, String description) {
        if (!SKU.matcher(sku).matches()) {
            throw new BusinessRuleException("invalid-sku", "A SKU has 2-40 capital letters, digits or hyphens");
        }
        return new Product(sku, name, description, true);
    }

    public void describe(String newName, String newDescription) {
        name = newName;
        description = newDescription;
    }

    public void withdraw() {
        active = false;
    }

    public ProductView view() {
        return new ProductView(sku, name, description, active);
    }
}
