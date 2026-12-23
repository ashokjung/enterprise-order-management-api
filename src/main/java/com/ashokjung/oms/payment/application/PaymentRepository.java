package com.ashokjung.oms.payment.application;

import com.ashokjung.oms.payment.domain.Payment;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository {

    Optional<Payment> findByOrder(UUID orderId);

    void add(Payment payment);

    void update(Payment payment);
}
