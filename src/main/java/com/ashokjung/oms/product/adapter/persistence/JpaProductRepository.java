package com.ashokjung.oms.product.adapter.persistence;

import com.ashokjung.oms.product.api.ProductView;
import com.ashokjung.oms.product.application.ProductRepository;
import com.ashokjung.oms.product.domain.Product;
import com.ashokjung.oms.shared.application.PageQuery;
import com.ashokjung.oms.shared.application.PageResult;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

@Repository
class JpaProductRepository implements ProductRepository {

    private final ProductJpaRepository jpa;

    JpaProductRepository(ProductJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Product> findBySku(String sku) {
        return jpa.findById(sku).map(ProductEntity::toDomain);
    }

    @Override
    public List<Product> findAllBySku(Set<String> skus) {
        return jpa.findAllById(skus).stream().map(ProductEntity::toDomain).toList();
    }

    @Override
    public PageResult<Product> findActive(PageQuery query) {
        Page<ProductEntity> page = jpa.findActive(PageRequest.of(query.page(), query.size(), Sort.by("name", "sku")));
        return new PageResult<>(page.getContent().stream().map(ProductEntity::toDomain).toList(), query.page(), query.size(),
                page.getTotalElements());
    }

    @Override
    public void save(Product product) {
        ProductView view = product.view();
        jpa.findById(view.sku()).ifPresentOrElse(entity -> entity.copy(view), () -> {
            ProductEntity entity = new ProductEntity();
            entity.copy(view);
            jpa.save(entity);
        });
    }
}
