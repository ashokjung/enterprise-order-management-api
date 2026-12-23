package com.ashokjung.oms.payment.adapter.gateway;

import com.ashokjung.oms.payment.application.PaymentGateway;
import com.ashokjung.oms.shared.domain.Money;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Stand-in for a real provider, for local use and tests. It is active only with {@code oms.payment-gateway=simulated}; without
 * that setting the application refuses to start until a real {@link PaymentGateway} exists, so it cannot reach production by accident.
 */
@Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "oms.payment-gateway", havingValue = "simulated")
public class SimulatedPaymentGateway implements PaymentGateway {

    private static final Logger LOG = LoggerFactory.getLogger(SimulatedPaymentGateway.class);

    @Override
    public Authorization authorize(UUID paymentId, String paymentToken, Money amount) {
        LOG.info("Simulated authorization of {} {} for payment {}", amount.amount(), amount.currency(), paymentId);
        return switch (paymentToken) {
            case "tok_declined" -> new Authorization(false, null, "INSUFFICIENT_FUNDS");
            case "tok_unavailable" -> throw new IllegalStateException("Payment provider is not available");
            default -> new Authorization(true, "sim_" + paymentId, null);
        };
    }

    @Override
    public void capture(UUID paymentId, Money amount) {
        LOG.info("Simulated capture for payment {}", paymentId);
    }

    @Override
    public void cancelAuthorization(UUID paymentId) {
        LOG.info("Simulated cancellation for payment {}", paymentId);
    }

    @Override
    public void refund(UUID paymentId, UUID refundId, Money amount) {
        LOG.info("Simulated refund {} for payment {}", refundId, paymentId);
    }
}
