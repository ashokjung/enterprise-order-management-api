package com.ashokjung.oms.payment.domain;

import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.ConflictException;
import com.ashokjung.oms.shared.domain.Money;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** One payment per order. Never refunds more than was captured. */
public final class Payment {

    private final UUID id;
    private final UUID orderId;
    private final Money amount;
    private final Map<UUID, Refund> refunds = new LinkedHashMap<>();
    private final long version;
    private PaymentStatus status;
    private String providerReference;
    private String declineReason;

    public Payment(UUID id, UUID orderId, Money amount, PaymentStatus status, String providerReference, String declineReason,
                   List<Refund> refunds, long version) {
        this.id = id;
        this.orderId = orderId;
        this.amount = amount;
        this.status = status;
        this.providerReference = providerReference;
        this.declineReason = declineReason;
        this.version = version;
        refunds.forEach(r -> this.refunds.put(r.id(), r));
    }

    public static Payment start(UUID orderId, Money amount) {
        return new Payment(UUID.randomUUID(), orderId, amount, PaymentStatus.PENDING, null, null, List.of(), 0);
    }

    public void authorized(String reference) {
        move(PaymentStatus.AUTHORIZED, PaymentStatus.PENDING);
        providerReference = reference;
    }

    public void declined(String reason) {
        move(PaymentStatus.DECLINED, PaymentStatus.PENDING);
        declineReason = reason;
    }

    public void captured() {
        move(PaymentStatus.CAPTURED, PaymentStatus.AUTHORIZED);
    }

    public void voided() {
        move(PaymentStatus.VOIDED, PaymentStatus.PENDING, PaymentStatus.AUTHORIZED);
    }

    /** Registers the refund before the provider is called, so that a crash can never hide it. */
    public void startRefund(UUID refundId, Money refund) {
        if (refunds.containsKey(refundId)) {
            return;
        }
        if (status != PaymentStatus.CAPTURED) {
            throw new ConflictException("payment-state", "Only a captured payment can be refunded, this one is " + status);
        }
        if (!refund.positive() || refundedOrPending().plus(refund).compareTo(amount) > 0) {
            throw new BusinessRuleException("refund-exceeds-payment", "Refunds cannot be more than the captured amount");
        }
        refunds.put(refundId, new Refund(refundId, refund, false));
    }

    public void refundCompleted(UUID refundId) {
        refunds.computeIfPresent(refundId, (id, r) -> new Refund(id, r.amount(), true));
    }

    public Money refundedOrPending() {
        return refunds.values().stream().map(Refund::amount).reduce(Money.zero(amount.currency()), Money::plus);
    }

    private void move(PaymentStatus target, PaymentStatus... allowedFrom) {
        if (!Arrays.asList(allowedFrom).contains(status)) {
            throw new ConflictException("payment-state", "Payment cannot go from " + status + " to " + target);
        }
        status = target;
    }

    public UUID id() {
        return id;
    }

    public UUID orderId() {
        return orderId;
    }

    public Money amount() {
        return amount;
    }

    public PaymentStatus status() {
        return status;
    }

    public String providerReference() {
        return providerReference;
    }

    public String declineReason() {
        return declineReason;
    }

    public List<Refund> refunds() {
        return List.copyOf(refunds.values());
    }

    public long version() {
        return version;
    }
}
