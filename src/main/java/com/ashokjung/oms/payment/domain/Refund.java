package com.ashokjung.oms.payment.domain;

import com.ashokjung.oms.shared.domain.Money;
import java.util.UUID;

public record Refund(UUID id, Money amount, boolean completed) {
}
