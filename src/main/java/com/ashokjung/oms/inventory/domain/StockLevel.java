package com.ashokjung.oms.inventory.domain;

import com.ashokjung.oms.shared.domain.BusinessRuleException;

/** Stock of one SKU. The database enforces the same rule with a CHECK constraint. */
public record StockLevel(String sku, int onHand, int reserved) {

    public StockLevel {
        if (reserved < 0 || onHand < reserved) {
            throw new BusinessRuleException("invalid-stock", "Stock on hand cannot be lower than the reserved quantity");
        }
    }

    public int available() {
        return onHand - reserved;
    }
}
