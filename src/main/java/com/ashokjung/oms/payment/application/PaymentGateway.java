package com.ashokjung.oms.payment.application;

import com.ashokjung.oms.shared.domain.Money;
import java.util.UUID;

/** The payment provider. Every call is idempotent on the key we pass, so a repeated call never charges twice. */
public interface PaymentGateway {

    Authorization authorize(UUID paymentId, String paymentToken, Money amount);

    void capture(UUID paymentId, Money amount);

    /** Must succeed even when the outcome of the authorization is unknown to us. */
    void cancelAuthorization(UUID paymentId);

    void refund(UUID paymentId, UUID refundId, Money amount);

    record Authorization(boolean approved, String reference, String declineReason) {
    }
}
