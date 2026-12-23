package com.ashokjung.oms.returns.adapter.persistence;

import jakarta.persistence.Embeddable;

@Embeddable
record ReturnLineRow(String sku, int quantity) {
}
