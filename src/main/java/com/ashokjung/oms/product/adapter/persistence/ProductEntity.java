package com.ashokjung.oms.product.adapter.persistence;

import com.ashokjung.oms.product.api.ProductView;
import com.ashokjung.oms.product.domain.Product;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "product")
class ProductEntity {

    @Id
    String sku;
    String name;
    String description;
    boolean active;
    @Version
    Long version;

    void copy(ProductView v) {
        sku = v.sku();
        name = v.name();
        description = v.description();
        active = v.active();
    }

    Product toDomain() {
        return new Product(sku, name, description, active);
    }
}
