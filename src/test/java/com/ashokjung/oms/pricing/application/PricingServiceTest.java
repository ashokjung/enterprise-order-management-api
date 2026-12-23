package com.ashokjung.oms.pricing.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ashokjung.oms.pricing.api.Quote;
import com.ashokjung.oms.pricing.api.QuoteLine;
import com.ashokjung.oms.pricing.domain.Discount;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.ConflictException;
import com.ashokjung.oms.shared.domain.ForbiddenException;
import com.ashokjung.oms.shared.domain.Money;
import com.ashokjung.oms.shared.domain.NotFoundException;
import com.ashokjung.oms.support.OmsWorld;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PricingServiceTest {

    private final OmsWorld world = new OmsWorld();

    @BeforeEach
    void catalogue() {
        world.sell("MUG", "10.00", 0);
        world.sell("PEN", "0.99", 0);
        world.pricing.createDiscount(OmsWorld.ADMIN, new Discount("TEN", BigDecimal.TEN, Money.of("20.00", "EUR"),
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z")));
    }

    private Quote quote(String code, QuoteLine... lines) {
        return world.pricing.quote("EUR", List.of(lines), code);
    }

    @Test
    void addsUpLinesAndMergesTheSameSku() {
        Quote quote = quote(null, new QuoteLine("MUG", 1), new QuoteLine("PEN", 3), new QuoteLine("MUG", 1));
        assertThat(quote.lines()).hasSize(2);
        assertThat(quote.total()).isEqualTo(Money.of("22.97", "EUR"));
        assertThat(world.pricing.getPrice("PEN", "EUR")).isEqualTo(Money.of("0.99", "EUR"));
    }

    @Test
    void appliesADiscountFromItsMinimumWhileItIsValid() {
        assertThat(quote("TEN", new QuoteLine("MUG", 2)).total()).isEqualTo(Money.of("18.00", "EUR"));
        assertThatThrownBy(() -> quote("TEN", new QuoteLine("MUG", 1))).hasMessageContaining("at least");
        assertThatThrownBy(() -> quote("NOPE", new QuoteLine("MUG", 2))).hasMessageContaining("does not exist");
        world.clock.advance(Duration.ofDays(60));
        assertThatThrownBy(() -> quote("TEN", new QuoteLine("MUG", 2))).hasMessageContaining("not valid");
    }

    @Test
    void refusesWhatCannotBeSold() {
        assertThatThrownBy(() -> quote(null)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> quote(null, new QuoteLine("MUG", 0))).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> quote(null, new QuoteLine("GHOST", 1))).hasMessageContaining("GHOST");
        assertThatThrownBy(() -> world.pricing.quote("USD", List.of(new QuoteLine("MUG", 1)), null)).hasMessageContaining("no price in USD");
        world.products.withdraw(OmsWorld.ADMIN, "MUG");
        assertThatThrownBy(() -> quote(null, new QuoteLine("MUG", 1))).hasMessageContaining("Not available");
    }

    @Test
    void onlyFinanceChangesPrices() {
        Money price = Money.of("1.00", "EUR");
        assertThatThrownBy(() -> world.pricing.setPrice(OmsWorld.ALICE, "MUG", price)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> world.pricing.setPrice(OmsWorld.ADMIN, "MUG", Money.zero("EUR"))).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> world.pricing.getPrice("MUG", "USD")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void validatesDiscounts() {
        Instant now = world.clock.instant();
        Money none = Money.zero("EUR");
        assertThatThrownBy(() -> new Discount("X", BigDecimal.valueOf(101), none, now, now.plusSeconds(1))).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> new Discount("X", BigDecimal.ONE, none, now, now)).isInstanceOf(BusinessRuleException.class);
        Discount duplicate = new Discount("TEN", BigDecimal.ONE, none, now, now.plusSeconds(1));
        assertThatThrownBy(() -> world.pricing.createDiscount(OmsWorld.ADMIN, duplicate)).isInstanceOf(ConflictException.class);
    }
}
