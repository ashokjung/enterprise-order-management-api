package com.ashokjung.oms.payment.adapter.persistence;

import com.ashokjung.oms.payment.application.PaymentRepository;
import com.ashokjung.oms.payment.domain.Payment;
import com.ashokjung.oms.platform.persistence.Versions;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaPaymentRepository implements PaymentRepository {

    private final PaymentJpaRepository jpa;

    JpaPaymentRepository(PaymentJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Payment> findByOrder(UUID orderId) {
        return jpa.findByOrderId(orderId).map(PaymentEntity::toDomain);
    }

    @Override
    public void add(Payment payment) {
        PaymentEntity entity = new PaymentEntity();
        entity.copy(payment);
        jpa.save(entity);
    }

    @Override
    public void update(Payment payment) {
        PaymentEntity entity = jpa.findById(payment.id()).orElseThrow();
        Versions.requireSame(payment.version(), entity.version, payment.id());
        entity.copy(payment);
    }
}
