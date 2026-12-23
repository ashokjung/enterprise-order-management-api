package com.ashokjung.oms.cart.adapter.persistence;

import com.ashokjung.oms.cart.application.CartRepository;
import com.ashokjung.oms.cart.domain.Cart;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaCartRepository implements CartRepository {

    private final CartJpaRepository jpa;

    JpaCartRepository(CartJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Cart> find(UUID customerId) {
        return jpa.findById(customerId).map(entity -> new Cart(entity.customerId, entity.items));
    }

    @Override
    public void save(Cart cart) {
        CartEntity entity = jpa.findById(cart.customerId()).orElseGet(() -> {
            CartEntity created = new CartEntity();
            created.customerId = cart.customerId();
            return jpa.save(created);
        });
        entity.items.keySet().retainAll(cart.items().keySet());
        entity.items.putAll(cart.items());
    }
}
