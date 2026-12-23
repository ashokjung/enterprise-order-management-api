package com.ashokjung.oms.order.domain;

import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.Money;

/** Price and name are copied from the quote at order time. */
public record OrderLine(String sku, String name, int quantity, Money unitPrice) {

    public OrderLine {
        if (quantity < 1) {
            throw new BusinessRuleException("invalid-quantity", "Quantity must be at least 1");
        }
    }

    public Money total() {
        return unitPrice.times(quantity);
    }
}
