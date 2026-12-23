package com.ashokjung.oms.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void usesTheScaleOfTheCurrency() {
        assertThat(Money.of("10", "EUR")).isEqualTo(Money.of("10.00", "EUR"));
        assertThat(Money.of("10.4", "JPY").amount()).isEqualByComparingTo("10");
        assertThat(new Money(new BigDecimal("12.5000"), "EUR").amount().scale()).isEqualTo(2);
    }

    @Test
    void addsSubtractsAndMultiplies() {
        Money ten = Money.of("10.00", "EUR");
        assertThat(ten.plus(Money.of("0.05", "EUR"))).isEqualTo(Money.of("10.05", "EUR"));
        assertThat(ten.minus(Money.of("12.00", "EUR")).negative()).isTrue();
        assertThat(ten.times(3)).isEqualTo(Money.of("30.00", "EUR"));
        assertThat(ten.compareTo(Money.of("9.99", "EUR"))).isPositive();
    }

    @Test
    void refusesToMixCurrencies() {
        assertThatThrownBy(() -> Money.of("1", "EUR").plus(Money.of("1", "USD"))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void proratesAndHandlesAnEmptyWhole() {
        Money paid = Money.of("10.00", "EUR");
        assertThat(paid.prorate(Money.of("1", "EUR"), Money.of("3", "EUR"))).isEqualTo(Money.of("3.33", "EUR"));
        assertThat(paid.prorate(Money.zero("EUR"), Money.zero("EUR"))).isEqualTo(Money.zero("EUR"));
        assertThat(paid.percent(new BigDecimal("12.5"))).isEqualTo(Money.of("1.25", "EUR"));
    }
}
