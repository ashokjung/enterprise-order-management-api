package com.ashokjung.oms.cart.api;

import com.ashokjung.oms.pricing.api.QuoteLine;
import java.util.List;
import java.util.UUID;

public interface CartAccess {

    /** Returns the cart's lines and empties it. Runs inside the caller's transaction. */
    List<QuoteLine> checkOut(UUID customerId);
}
