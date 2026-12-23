package com.ashokjung.oms.pricing.api;

import java.util.List;

public interface PriceQuoter {

    /** Prices the lines now. The caller stores the result; later price changes never touch an existing order. */
    Quote quote(String currency, List<QuoteLine> lines, String discountCode);
}
