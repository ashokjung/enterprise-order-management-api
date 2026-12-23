package com.ashokjung.oms.order.domain;

/** What a cancellation request led to, which decides the compensation that must follow. */
public enum Cancellation {
    DONE, WAITING_FOR_WAREHOUSE, ALREADY_REQUESTED
}
