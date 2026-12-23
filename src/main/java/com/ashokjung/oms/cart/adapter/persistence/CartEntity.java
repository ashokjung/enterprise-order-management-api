package com.ashokjung.oms.cart.adapter.persistence;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "cart")
class CartEntity {

    @Id
    UUID customerId;
    @ElementCollection
    @CollectionTable(name = "cart_item", joinColumns = @JoinColumn(name = "customer_id"))
    @MapKeyColumn(name = "sku")
    @Column(name = "quantity")
    Map<String, Integer> items = new HashMap<>();
    @Version
    Long version;
}
