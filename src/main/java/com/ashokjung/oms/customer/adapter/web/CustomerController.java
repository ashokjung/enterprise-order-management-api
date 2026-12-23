package com.ashokjung.oms.customer.adapter.web;

import com.ashokjung.oms.customer.api.CustomerView;
import com.ashokjung.oms.customer.application.CustomerService;
import com.ashokjung.oms.platform.web.CurrentActor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customers")
@Tag(name = "Customers")
class CustomerController {

    record RegisterRequest(@NotBlank @Size(max = 200) String name, @NotBlank @Email @Size(max = 320) String email) {
    }

    record CustomerResponse(UUID id, String name, String email, boolean active) {

        static CustomerResponse of(CustomerView v) {
            return new CustomerResponse(v.id(), v.name(), v.email(), v.active());
        }
    }

    private final CustomerService customers;
    private final CurrentActor actor;

    CustomerController(CustomerService customers, CurrentActor actor) {
        this.customers = customers;
        this.actor = actor;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create the customer profile of the signed-in user")
    CustomerResponse register(@Valid @RequestBody RegisterRequest request) {
        return CustomerResponse.of(customers.register(actor.get(), request.name(), request.email()));
    }

    @GetMapping("/{id}")
    CustomerResponse get(@PathVariable UUID id) {
        return CustomerResponse.of(customers.get(actor.get(), id));
    }

    @PostMapping("/{id}/deactivate")
    CustomerResponse deactivate(@PathVariable UUID id) {
        return CustomerResponse.of(customers.deactivate(actor.get(), id));
    }
}
