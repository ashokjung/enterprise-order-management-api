package com.ashokjung.oms.customer.application;

import com.ashokjung.oms.customer.domain.Customer;
import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository {

    Optional<Customer> findById(UUID id);

    Optional<Customer> findBySubject(String subject);

    void save(Customer customer);
}
