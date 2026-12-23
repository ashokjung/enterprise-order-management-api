package com.ashokjung.oms.customer.application;

import com.ashokjung.oms.customer.api.CustomerDirectory;
import com.ashokjung.oms.customer.api.CustomerView;
import com.ashokjung.oms.customer.domain.Customer;
import com.ashokjung.oms.shared.application.Actor;
import com.ashokjung.oms.shared.application.Role;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.ConflictException;
import com.ashokjung.oms.shared.domain.NotFoundException;
import java.util.Optional;
import java.util.UUID;

public class CustomerService implements CustomerDirectory {

    private final CustomerRepository customers;
    private final TransactionRunner transactions;

    public CustomerService(CustomerRepository customers, TransactionRunner transactions) {
        this.customers = customers;
        this.transactions = transactions;
    }

    public CustomerView register(Actor actor, String name, String email) {
        return transactions.call(() -> {
            if (customers.findBySubject(actor.subject()).isPresent()) {
                throw new ConflictException("customer-exists", "This login already has a customer profile");
            }
            Customer customer = Customer.register(actor.subject(), name, email);
            customers.save(customer);
            return customer.view();
        });
    }

    public CustomerView get(Actor actor, UUID id) {
        return transactions.call(() -> customers.findById(id)
                .filter(c -> c.subject().equals(actor.subject()) || actor.hasAny(Role.ORDER_MANAGER, Role.ADMIN))
                .map(Customer::view)
                .orElseThrow(() -> new NotFoundException("Customer", id)));
    }

    public CustomerView deactivate(Actor actor, UUID id) {
        actor.requireAny(Role.ADMIN);
        return transactions.call(() -> {
            Customer customer = customers.findById(id).orElseThrow(() -> new NotFoundException("Customer", id));
            customer.deactivate();
            customers.save(customer);
            return customer.view();
        });
    }

    @Override
    public Optional<CustomerView> findBySubject(String subject) {
        return transactions.call(() -> customers.findBySubject(subject).map(Customer::view));
    }

    @Override
    public CustomerView requireActive(String subject) {
        CustomerView view = findBySubject(subject).orElseThrow(() ->
                new BusinessRuleException("customer-profile-required", "Create a customer profile first (POST /api/v1/customers)"));
        if (!view.active()) {
            throw new BusinessRuleException("customer-inactive", "This customer profile is deactivated");
        }
        return view;
    }
}
