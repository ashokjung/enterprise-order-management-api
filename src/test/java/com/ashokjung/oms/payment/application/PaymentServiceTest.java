package com.ashokjung.oms.payment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ashokjung.oms.payment.api.AuthorizePayment;
import com.ashokjung.oms.payment.api.CapturePayment;
import com.ashokjung.oms.payment.api.RefundPayment;
import com.ashokjung.oms.payment.api.VoidPayment;
import com.ashokjung.oms.payment.domain.Payment;
import com.ashokjung.oms.payment.domain.PaymentStatus;
import com.ashokjung.oms.payment.domain.Refund;
import com.ashokjung.oms.platform.messaging.MessageCatalog;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.ConflictException;
import com.ashokjung.oms.shared.domain.ForbiddenException;
import com.ashokjung.oms.shared.domain.Money;
import com.ashokjung.oms.shared.messaging.Envelope;
import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import com.ashokjung.oms.support.OmsWorld;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentServiceTest {

    private static final Money TEN = Money.of("10.00", "EUR");

    private final OmsWorld world = new OmsWorld();
    private final UUID order = UUID.randomUUID();

    private void send(IntegrationMessage message) {
        world.payments.handle(MessageCatalog.wrap(message, world.clock.instant()));
    }

    private Payment payment() {
        return world.payments.get(OmsWorld.ADMIN, order);
    }

    @Test
    void undoesAnAuthorizationThatWasCancelledWhileTheProviderWasWorking() {
        world.gateway.duringAuthorize = () -> send(new VoidPayment(order));
        send(new AuthorizePayment(order, TEN, "tok_visa"));
        assertThat(payment().status()).isEqualTo(PaymentStatus.VOIDED);
        assertThat(world.gateway.authorized).isEmpty();
    }

    @Test
    void neverChargesTwice() {
        send(new AuthorizePayment(order, TEN, "tok_visa"));
        send(new AuthorizePayment(order, TEN, "tok_visa"));
        Envelope capture = MessageCatalog.wrap(new CapturePayment(order), world.clock.instant());
        world.payments.handle(capture);
        world.payments.handle(capture);
        send(new CapturePayment(order));
        assertThat(payment().status()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(world.gateway.captured).hasSize(1);
    }

    @Test
    void neverRefundsMoreThanWasPaid() {
        send(new AuthorizePayment(order, TEN, "tok_visa"));
        UUID first = UUID.randomUUID();
        assertThatThrownBy(() -> send(new RefundPayment(first, order, TEN))).isInstanceOf(ConflictException.class);
        send(new CapturePayment(order));
        send(new RefundPayment(first, order, Money.of("6.00", "EUR")));
        send(new RefundPayment(first, order, Money.of("6.00", "EUR")));
        assertThatThrownBy(() -> send(new RefundPayment(UUID.randomUUID(), order, Money.of("4.01", "EUR"))))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(payment().refundedOrPending()).isEqualTo(Money.of("6.00", "EUR"));
        assertThat(payment().refunds()).allMatch(Refund::completed);
    }

    @Test
    void recordsADeclineAndIgnoresALateCancellation() {
        send(new AuthorizePayment(order, TEN, "tok_declined"));
        send(new VoidPayment(order));
        assertThat(payment().status()).isEqualTo(PaymentStatus.DECLINED);
        assertThat(payment().declineReason()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThatThrownBy(() -> send(new CapturePayment(order))).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> world.payments.get(OmsWorld.ALICE, order)).isInstanceOf(ForbiddenException.class);
    }
}
