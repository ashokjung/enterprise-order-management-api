package com.ashokjung.oms.payment.adapter.web;

import com.ashokjung.oms.payment.application.PaymentService;
import com.ashokjung.oms.payment.domain.Payment;
import com.ashokjung.oms.payment.domain.PaymentStatus;
import com.ashokjung.oms.platform.web.CurrentActor;
import com.ashokjung.oms.shared.domain.Money;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Payments", description = "Read only: payments change through the order workflow")
class PaymentController {

    record PaymentResponse(UUID id, UUID orderId, PaymentStatus status, Money amount, Money refunded, String declineReason) {
    }

    private final PaymentService payments;
    private final CurrentActor actor;

    PaymentController(PaymentService payments, CurrentActor actor) {
        this.payments = payments;
        this.actor = actor;
    }

    @GetMapping("/by-order/{orderId}")
    PaymentResponse get(@PathVariable UUID orderId) {
        Payment p = payments.get(actor.get(), orderId);
        return new PaymentResponse(p.id(), p.orderId(), p.status(), p.amount(), p.refundedOrPending(), p.declineReason());
    }
}
