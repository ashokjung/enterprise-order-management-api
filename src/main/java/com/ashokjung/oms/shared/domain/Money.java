package com.ashokjung.oms.shared.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/** Monetary amount. Always held at the currency's own scale, so two equal amounts are always equal objects. */
public record Money(BigDecimal amount, String currency) implements Comparable<Money> {

    public Money {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        int digits = known(currency).getDefaultFractionDigits();
        amount = amount.setScale(Math.max(digits, 0), RoundingMode.HALF_EVEN);
    }

    public static Money of(String amount, String currency) {
        return new Money(new BigDecimal(amount), currency);
    }

    public static Money zero(String currency) {
        return new Money(BigDecimal.ZERO, currency);
    }

    public Money plus(Money other) {
        return new Money(amount.add(sameCurrency(other).amount), currency);
    }

    public Money minus(Money other) {
        return new Money(amount.subtract(sameCurrency(other).amount), currency);
    }

    public Money times(int factor) {
        return new Money(amount.multiply(BigDecimal.valueOf(factor)), currency);
    }

    /** This amount multiplied by part/whole, rounded once at the end. */
    public Money prorate(Money part, Money whole) {
        sameCurrency(part);
        sameCurrency(whole);
        if (whole.amount.signum() == 0) {
            return zero(currency);
        }
        int scale = amount.scale();
        return new Money(amount.multiply(part.amount).divide(whole.amount, scale, RoundingMode.HALF_EVEN), currency);
    }

    public Money percent(BigDecimal percentage) {
        return new Money(amount.multiply(percentage).movePointLeft(2), currency);
    }

    // Not named isX/getX on purpose: JSON mappers would publish such methods as extra fields.
    public boolean negative() {
        return amount.signum() < 0;
    }

    public boolean positive() {
        return amount.signum() > 0;
    }

    @Override
    public int compareTo(Money other) {
        return amount.compareTo(sameCurrency(other).amount);
    }

    private static Currency known(String code) {
        try {
            return Currency.getInstance(code);
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("invalid-currency", "Not an ISO 4217 currency: " + code);
        }
    }

    private Money sameCurrency(Money other) {
        if (!currency.equals(other.currency)) {
            throw new BusinessRuleException("currency-mismatch", "Cannot combine " + currency + " and " + other.currency);
        }
        return other;
    }
}
