package com.ashokjung.oms.pricing.application;

import com.ashokjung.oms.pricing.domain.Discount;
import com.ashokjung.oms.shared.domain.Money;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface PriceRepository {

    Map<String, Money> findPrices(String currency, Set<String> skus);

    void savePrice(String sku, Money price);

    Optional<Discount> findDiscount(String code);

    void saveDiscount(Discount discount);
}
