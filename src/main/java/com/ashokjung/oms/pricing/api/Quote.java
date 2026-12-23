package com.ashokjung.oms.pricing.api;

import com.ashokjung.oms.shared.domain.Money;
import java.util.List;

public record Quote(List<PricedLine> lines, Money subtotal, Money discount, Money total, String discountCode) {
}
