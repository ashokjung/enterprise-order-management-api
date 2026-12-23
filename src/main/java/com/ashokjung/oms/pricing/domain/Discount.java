package com.ashokjung.oms.pricing.domain;

import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.Money;
import java.math.BigDecimal;
import java.time.Instant;

/** Percentage discount on a whole order, valid for a period and from a minimum subtotal. */
public record Discount(String code, BigDecimal percentage, Money minimumSubtotal, Instant validFrom, Instant validUntil) {

    public Discount {
        if (percentage.signum() <= 0 || percentage.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new BusinessRuleException("invalid-discount", "A discount must be more than 0 and at most 100 percent");
        }
        if (!validFrom.isBefore(validUntil)) {
            throw new BusinessRuleException("invalid-discount", "validFrom must be before validUntil");
        }
    }

    public Money amountFor(Money subtotal, Instant now) {
        if (now.isBefore(validFrom) || !now.isBefore(validUntil)) {
            throw new BusinessRuleException("discount-not-valid", "Discount " + code + " is not valid today");
        }
        if (subtotal.compareTo(minimumSubtotal) < 0) {
            throw new BusinessRuleException("discount-minimum", "Discount " + code + " needs a subtotal of at least "
                    + minimumSubtotal.amount() + " " + minimumSubtotal.currency());
        }
        return subtotal.percent(percentage);
    }
}
