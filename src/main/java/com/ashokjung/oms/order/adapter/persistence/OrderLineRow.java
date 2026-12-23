package com.ashokjung.oms.order.adapter.persistence;

import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

@Embeddable
record OrderLineRow(String sku, String name, int quantity, BigDecimal unitPrice) {
}
