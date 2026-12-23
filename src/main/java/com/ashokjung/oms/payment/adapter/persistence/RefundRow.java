package com.ashokjung.oms.payment.adapter.persistence;

import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.util.UUID;

@Embeddable
record RefundRow(UUID refundId, BigDecimal amount, boolean completed) {
}
