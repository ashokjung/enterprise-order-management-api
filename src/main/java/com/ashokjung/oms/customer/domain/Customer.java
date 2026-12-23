package com.ashokjung.oms.customer.domain;

import com.ashokjung.oms.customer.api.CustomerView;
import java.util.Locale;
import java.util.UUID;

/** A person who can own carts and orders. Identity comes from the login (JWT subject), never from a request body. */
public final class Customer {

    private final UUID id;
    private final String subject;
    private final String name;
    private final String email;
    private boolean active;

    public Customer(UUID id, String subject, String name, String email, boolean active) {
        this.id = id;
        this.subject = subject;
        this.name = name;
        this.email = email;
        this.active = active;
    }

    public static Customer register(String subject, String name, String email) {
        return new Customer(UUID.randomUUID(), subject, name.strip(), email.strip().toLowerCase(Locale.ROOT), true);
    }

    public void deactivate() {
        active = false;
    }

    public UUID id() {
        return id;
    }

    public String subject() {
        return subject;
    }

    public CustomerView view() {
        return new CustomerView(id, subject, name, email, active);
    }
}
