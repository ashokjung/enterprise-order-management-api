package com.ashokjung.oms.product.adapter.persistence;

import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ProductJpaRepository extends JpaRepository<ProductEntity, String> {

    @Query("select p from ProductEntity p where p.active = true")
    Page<ProductEntity> findActive(org.springframework.data.domain.Pageable page);
}
