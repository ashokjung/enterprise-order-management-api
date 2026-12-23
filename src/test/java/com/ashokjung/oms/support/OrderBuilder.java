package com.ashokjung.oms.support;

import com.ashokjung.oms.order.application.PlaceOrder;
import com.ashokjung.oms.order.domain.Order;
import com.ashokjung.oms.pricing.api.QuoteLine;
import com.ashokjung.oms.shared.application.Actor;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Test data builder: a valid order by default, change only what the test is about. */
public final class OrderBuilder {

    private final OmsWorld world;
    private final List<QuoteLine> items = new ArrayList<>();
    private Actor customer = OmsWorld.ALICE;
    private String token = "tok_visa";
    private String discount;
    private boolean autoConfirm = true;
    private String key = UUID.randomUUID().toString();

    OrderBuilder(OmsWorld world) {
        this.world = world;
    }

    public OrderBuilder by(Actor actor) {
        customer = actor;
        return this;
    }

    public OrderBuilder item(String sku, int quantity) {
        items.add(new QuoteLine(sku, quantity));
        return this;
    }

    public OrderBuilder token(String value) {
        token = value;
        return this;
    }

    public OrderBuilder discount(String code) {
        discount = code;
        return this;
    }

    public OrderBuilder manualConfirm() {
        autoConfirm = false;
        return this;
    }

    public OrderBuilder key(String value) {
        key = value;
        return this;
    }

    /** Without items the customer's cart is ordered. */
    public Order place() {
        return world.orders.place(customer, new PlaceOrder("EUR", items.isEmpty() ? null : items, discount, token, autoConfirm), key);
    }
}
