package com.ashokjung.oms.returns.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ashokjung.oms.order.api.OrderSnapshot;
import com.ashokjung.oms.order.api.OrderedLine;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.Money;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReturnPolicyTest {

    private static final Instant DELIVERED = Instant.parse("2026-01-10T00:00:00Z");
    private static final Instant NOW = Instant.parse("2026-01-15T00:00:00Z");
    /** Three items of 3.33 with a discount: 9.99 becomes 8.99, which does not divide evenly. */
    private static final OrderSnapshot ORDER = new OrderSnapshot(UUID.randomUUID(), UUID.randomUUID(),
            List.of(new OrderedLine("MUG", 3, Money.of("3.33", "EUR"))), Money.of("9.99", "EUR"), Money.of("8.99", "EUR"), DELIVERED);

    private static ReturnRequest returned(int quantity, Money refund, ReturnStatus status) {
        return new ReturnRequest(UUID.randomUUID(), ORDER.id(), List.of(new ReturnLine("MUG", quantity)), "x", refund, status, NOW, 0);
    }

    private static Money refund(List<ReturnRequest> earlier, ReturnLine... lines) {
        return ReturnPolicy.refundFor(ORDER, earlier, List.of(lines), NOW);
    }

    @Test
    void returningEveryItemOneByOneRefundsExactlyWhatWasPaid() {
        List<ReturnRequest> earlier = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            earlier.add(returned(1, refund(earlier, new ReturnLine("MUG", 1)), ReturnStatus.REFUNDED));
        }
        assertThat(earlier.stream().map(ReturnRequest::refund).reduce(Money.zero("EUR"), Money::plus)).isEqualTo(ORDER.total());
    }

    @Test
    void cannotReturnMoreThanWasOrdered() {
        List<ReturnRequest> earlier = List.of(returned(2, Money.of("5.99", "EUR"), ReturnStatus.REQUESTED));
        assertThatThrownBy(() -> refund(earlier, new ReturnLine("MUG", 2))).hasMessageContaining("than ordered");
        assertThatThrownBy(() -> refund(List.of(), new ReturnLine("MUG", 2), new ReturnLine("MUG", 2))).hasMessageContaining("than ordered");
        assertThatThrownBy(() -> refund(List.of(), new ReturnLine("GHOST", 1))).hasMessageContaining("Not part of this order");
        assertThatThrownBy(() -> refund(List.of(), new ReturnLine("MUG", 0))).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> refund(List.of())).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void rejectedReturnsDoNotCount() {
        List<ReturnRequest> earlier = List.of(returned(3, ORDER.total(), ReturnStatus.REJECTED));
        assertThat(refund(earlier, new ReturnLine("MUG", 3))).isEqualTo(ORDER.total());
    }

    @Test
    void closesAfterThirtyDays() {
        Instant late = DELIVERED.plus(ReturnPolicy.WINDOW).plusSeconds(1);
        assertThatThrownBy(() -> ReturnPolicy.refundFor(ORDER, List.of(), List.of(new ReturnLine("MUG", 1)), late))
                .hasMessageContaining("30 days");
    }
}
