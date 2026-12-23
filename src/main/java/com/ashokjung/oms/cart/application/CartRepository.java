package com.ashokjung.oms.cart.application;

import com.ashokjung.oms.cart.domain.Cart;
import java.util.Optional;
import java.util.UUID;

public interface CartRepository {

    Optional<Cart> find(UUID customerId);

    void save(Cart cart);
}
