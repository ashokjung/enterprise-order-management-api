package com.ashokjung.oms.fulfilment.adapter.persistence;

import jakarta.persistence.Embeddable;

@Embeddable
record FulfilmentLineRow(String sku, int quantity) {
}
