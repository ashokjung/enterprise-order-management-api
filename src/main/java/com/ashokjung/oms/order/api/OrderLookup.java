package com.ashokjung.oms.order.api;

import com.ashokjung.oms.shared.application.Actor;
import java.util.UUID;

public interface OrderLookup {

    /** The order if this caller may see it; otherwise "not found", so that nobody can probe for other people's orders. */
    OrderSnapshot requireVisible(Actor actor, UUID orderId);

    /** The order if it belongs to the caller. Being staff is not enough. */
    OrderSnapshot requireOwned(Actor actor, UUID orderId);
}
