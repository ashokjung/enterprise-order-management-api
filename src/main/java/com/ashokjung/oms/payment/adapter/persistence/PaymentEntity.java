package com.ashokjung.oms.payment.adapter.persistence;

import com.ashokjung.oms.payment.domain.Payment;
import com.ashokjung.oms.payment.domain.PaymentStatus;
import com.ashokjung.oms.payment.domain.Refund;
import com.ashokjung.oms.shared.domain.Money;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "payment")
class PaymentEntity {

    @Id
    UUID id;
    UUID orderId;
    BigDecimal amount;
    String currency;
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    PaymentStatus status;
    String providerReference;
    String declineReason;
    @ElementCollection
    @CollectionTable(name = "payment_refund", joinColumns = @JoinColumn(name = "payment_id"))
    @OrderColumn(name = "line_no")
    List<RefundRow> refunds = new ArrayList<>();
    @Version
    Long version;

    void copy(Payment p) {
        id = p.id();
        orderId = p.orderId();
        amount = p.amount().amount();
        currency = p.amount().currency();
        status = p.status();
        providerReference = p.providerReference();
        declineReason = p.declineReason();
        List<RefundRow> rows = p.refunds().stream().map(r -> new RefundRow(r.id(), r.amount().amount(), r.completed())).toList();
        for (int i = 0; i < rows.size(); i++) {
            if (i < refunds.size()) {
                refunds.set(i, rows.get(i));
            } else {
                refunds.add(rows.get(i));
            }
        }
    }

    Payment toDomain() {
        return new Payment(id, orderId, new Money(amount, currency), status, providerReference, declineReason,
                refunds.stream().map(r -> new Refund(r.refundId(), new Money(r.amount(), currency), r.completed())).toList(), version);
    }
}
