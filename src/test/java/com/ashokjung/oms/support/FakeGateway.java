package com.ashokjung.oms.support;

import com.ashokjung.oms.payment.application.PaymentGateway;
import com.ashokjung.oms.shared.domain.Money;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Payment provider that remembers what it holds, so that tests can check for stranded money. */
public final class FakeGateway implements PaymentGateway {

    public final Map<UUID, Money> authorized = new HashMap<>();
    public final Map<UUID, Money> captured = new HashMap<>();
    public final Map<UUID, Money> refunds = new HashMap<>();
    public final Set<UUID> cancelled = new HashSet<>();
    /** Runs while the provider is "thinking", outside of any transaction. */
    public Runnable duringAuthorize = () -> { };
    private final InMemoryTransactions transactions;

    FakeGateway(InMemoryTransactions transactions) {
        this.transactions = transactions;
    }

    @Override
    public Authorization authorize(UUID paymentId, String paymentToken, Money amount) {
        outsideTransaction();
        duringAuthorize.run();
        if ("tok_declined".equals(paymentToken)) {
            return new Authorization(false, null, "INSUFFICIENT_FUNDS");
        }
        if (!cancelled.contains(paymentId) && !captured.containsKey(paymentId)) {
            authorized.put(paymentId, amount);
        }
        return new Authorization(true, "ref-" + paymentId, null);
    }

    @Override
    public void capture(UUID paymentId, Money amount) {
        outsideTransaction();
        if (authorized.remove(paymentId) != null) {
            captured.put(paymentId, amount);
        }
        if (!captured.containsKey(paymentId)) {
            throw new IllegalStateException("Nothing to capture");
        }
    }

    @Override
    public void cancelAuthorization(UUID paymentId) {
        outsideTransaction();
        authorized.remove(paymentId);
        cancelled.add(paymentId);
    }

    @Override
    public void refund(UUID paymentId, UUID refundId, Money amount) {
        outsideTransaction();
        refunds.put(refundId, amount);
    }

    private void outsideTransaction() {
        if (transactions.active()) {
            throw new AssertionError("The provider must never be called inside a transaction");
        }
    }
}
