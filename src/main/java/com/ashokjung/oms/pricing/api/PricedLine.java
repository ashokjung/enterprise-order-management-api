package com.ashokjung.oms.pricing.api;

import com.ashokjung.oms.shared.domain.Money;

public record PricedLine(String sku, String name, int quantity, Money unitPrice, Money lineTotal) {
}
