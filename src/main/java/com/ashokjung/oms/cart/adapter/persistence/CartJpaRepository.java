package com.ashokjung.oms.cart.adapter.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface CartJpaRepository extends JpaRepository<CartEntity, UUID> {
}
