package com.ashokjung.oms.product.api;

import java.util.Map;
import java.util.Set;

public interface ProductCatalog {

    /** Active products for these SKUs. Unknown or withdrawn SKUs are absent from the result. */
    Map<String, ProductView> findSellable(Set<String> skus);
}
