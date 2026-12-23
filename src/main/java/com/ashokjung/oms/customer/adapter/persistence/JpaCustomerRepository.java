package com.ashokjung.oms.customer.adapter.persistence;

import com.ashokjung.oms.customer.api.CustomerView;
import com.ashokjung.oms.customer.application.CustomerRepository;
import com.ashokjung.oms.customer.domain.Customer;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaCustomerRepository implements CustomerRepository {

    private final CustomerJpaRepository jpa;

    JpaCustomerRepository(CustomerJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Customer> findById(UUID id) {
        return jpa.findById(id).map(CustomerEntity::toDomain);
    }

    @Override
    public Optional<Customer> findBySubject(String subject) {
        return jpa.findBySubject(subject).map(CustomerEntity::toDomain);
    }

    @Override
    public void save(Customer customer) {
        CustomerView view = customer.view();
        jpa.findById(customer.id()).ifPresentOrElse(entity -> entity.active = view.active(), () -> jpa.save(new CustomerEntity(view)));
    }
}
