package com.ashokjung.oms.order.api;

import com.ashokjung.oms.shared.domain.Money;

public record OrderedLine(String sku, int quantity, Money unitPrice) {
}
