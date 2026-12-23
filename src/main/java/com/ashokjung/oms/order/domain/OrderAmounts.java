package com.ashokjung.oms.order.domain;

import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.Money;

public record OrderAmounts(Money subtotal, Money discount, Money total, String discountCode) {

    public OrderAmounts {
        if (discount.negative() || total.negative() || !subtotal.minus(discount).equals(total)) {
            throw new BusinessRuleException("invalid-total", "Total must be the subtotal less the discount and never negative");
        }
    }
}
