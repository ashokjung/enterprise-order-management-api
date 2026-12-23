package com.ashokjung.oms.order.application;

import com.ashokjung.oms.pricing.api.QuoteLine;
import java.util.List;

/** Null {@code items} means "order what is in my cart". */
public record PlaceOrder(String currency, List<QuoteLine> items, String discountCode, String paymentToken, boolean autoConfirm) {
}
