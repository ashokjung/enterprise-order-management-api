package com.ashokjung.oms.product.application;

import com.ashokjung.oms.product.domain.Product;
import com.ashokjung.oms.shared.application.PageQuery;
import com.ashokjung.oms.shared.application.PageResult;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface ProductRepository {

    Optional<Product> findBySku(String sku);

    List<Product> findAllBySku(Set<String> skus);

    PageResult<Product> findActive(PageQuery query);

    void save(Product product);
}
