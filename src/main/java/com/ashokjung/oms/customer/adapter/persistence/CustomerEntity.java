package com.ashokjung.oms.customer.adapter.persistence;

import com.ashokjung.oms.customer.api.CustomerView;
import com.ashokjung.oms.customer.domain.Customer;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;

@Entity
@Table(name = "customer")
class CustomerEntity {

    @Id
    UUID id;
    String subject;
    String name;
    String email;
    boolean active;
    @Version
    Long version;

    protected CustomerEntity() {
    }

    CustomerEntity(CustomerView v) {
        id = v.id();
        subject = v.subject();
        name = v.name();
        email = v.email();
        active = v.active();
    }

    Customer toDomain() {
        return new Customer(id, subject, name, email, active);
    }
}
