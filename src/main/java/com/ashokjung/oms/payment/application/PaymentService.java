package com.ashokjung.oms.payment.application;

import com.ashokjung.oms.payment.api.AuthorizePayment;
import com.ashokjung.oms.payment.api.CapturePayment;
import com.ashokjung.oms.payment.api.PaymentAuthorized;
import com.ashokjung.oms.payment.api.PaymentDeclined;
import com.ashokjung.oms.payment.api.PaymentRefunded;
import com.ashokjung.oms.payment.api.RefundPayment;
import com.ashokjung.oms.payment.api.VoidPayment;
import com.ashokjung.oms.payment.domain.Payment;
import com.ashokjung.oms.payment.domain.PaymentStatus;
import com.ashokjung.oms.shared.application.Actor;
import com.ashokjung.oms.shared.application.Role;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.domain.NotFoundException;
import com.ashokjung.oms.shared.messaging.Envelope;
import com.ashokjung.oms.shared.messaging.Inbox;
import com.ashokjung.oms.shared.messaging.MessageHandler;
import com.ashokjung.oms.shared.messaging.MessagePublisher;
import java.util.Optional;
import java.util.UUID;

/**
 * Talks to the provider strictly between two short transactions, never inside one. A slow provider therefore cannot
 * exhaust the connection pool, and a crash between the two is repaired by redelivery plus the provider's idempotency.
 */
public class PaymentService implements MessageHandler {

    private final PaymentRepository payments;
    private final PaymentGateway gateway;
    private final MessagePublisher publisher;
    private final Inbox inbox;
    private final TransactionRunner transactions;

    public PaymentService(PaymentRepository payments, PaymentGateway gateway, MessagePublisher publisher, Inbox inbox,
                          TransactionRunner transactions) {
        this.payments = payments;
        this.gateway = gateway;
        this.publisher = publisher;
        this.inbox = inbox;
        this.transactions = transactions;
    }

    @Override
    public String consumer() {
        return "payment";
    }

    public Payment get(Actor actor, UUID orderId) {
        actor.requireAny(Role.FINANCE_ADMIN, Role.ORDER_MANAGER, Role.ADMIN);
        return transactions.call(() -> load(orderId));
    }

    @Override
    public void handle(Envelope envelope) {
        UUID messageId = envelope.messageId();
        if (transactions.call(() -> inbox.alreadyProcessed(consumer(), messageId))) {
            return;
        }
        switch (envelope.payload()) {
            case AuthorizePayment command -> authorize(command, messageId);
            case CapturePayment command -> capture(command.orderId(), messageId);
            case VoidPayment command -> cancel(command.orderId(), messageId);
            case RefundPayment command -> refund(command, messageId);
            default -> throw new IllegalArgumentException("payment cannot handle " + envelope.type());
        }
    }

    private void authorize(AuthorizePayment command, UUID messageId) {
        Payment started = transactions.call(() -> payments.findByOrder(command.orderId()).orElseGet(() -> {
            Payment payment = Payment.start(command.orderId(), command.amount());
            payments.add(payment);
            return payment;
        }));
        if (started.status() != PaymentStatus.PENDING) {
            finish(messageId, () -> { });
            return;
        }
        PaymentGateway.Authorization result = gateway.authorize(started.id(), command.paymentToken(), command.amount());
        boolean cancelledMeanwhile = transactions.call(() -> {
            if (!inbox.claim(consumer(), messageId)) {
                return false;
            }
            Payment payment = load(command.orderId());
            if (payment.status() == PaymentStatus.VOIDED) {
                return result.approved();
            }
            if (result.approved()) {
                payment.authorized(result.reference());
                publisher.publish(new PaymentAuthorized(command.orderId()));
            } else {
                payment.declined(result.declineReason());
                publisher.publish(new PaymentDeclined(command.orderId(), result.declineReason()));
            }
            payments.update(payment);
            return false;
        });
        if (cancelledMeanwhile) {
            gateway.cancelAuthorization(started.id());
        }
    }

    private void capture(UUID orderId, UUID messageId) {
        Payment payment = transactions.call(() -> load(orderId));
        if (payment.status() == PaymentStatus.AUTHORIZED) {
            gateway.capture(payment.id(), payment.amount());
        }
        finish(messageId, () -> {
            Payment current = load(orderId);
            if (current.status() != PaymentStatus.CAPTURED) {
                current.captured();
                payments.update(current);
            }
        });
    }

    private void cancel(UUID orderId, UUID messageId) {
        Optional<Payment> found = transactions.call(() -> payments.findByOrder(orderId));
        boolean open = found.filter(PaymentService::voidable).isPresent();
        if (open) {
            gateway.cancelAuthorization(found.get().id());
        }
        finish(messageId, () -> {
            if (open) {
                Payment current = load(orderId);
                if (current.status() != PaymentStatus.VOIDED && current.status() != PaymentStatus.DECLINED) {
                    current.voided();
                    payments.update(current);
                }
            }
        });
    }

    private void refund(RefundPayment command, UUID messageId) {
        Payment payment = transactions.call(() -> {
            Payment loaded = load(command.orderId());
            loaded.startRefund(command.returnId(), command.amount());
            payments.update(loaded);
            return loaded;
        });
        gateway.refund(payment.id(), command.returnId(), command.amount());
        finish(messageId, () -> {
            Payment current = load(command.orderId());
            current.refundCompleted(command.returnId());
            payments.update(current);
            publisher.publish(new PaymentRefunded(command.returnId(), command.orderId(), command.amount()));
        });
    }

    private void finish(UUID messageId, Runnable effect) {
        transactions.run(() -> {
            if (inbox.claim(consumer(), messageId)) {
                effect.run();
            }
        });
    }

    private static boolean voidable(Payment payment) {
        return payment.status() == PaymentStatus.PENDING || payment.status() == PaymentStatus.AUTHORIZED;
    }

    private Payment load(UUID orderId) {
        return payments.findByOrder(orderId).orElseThrow(() -> new NotFoundException("Payment for order", orderId));
    }
}
