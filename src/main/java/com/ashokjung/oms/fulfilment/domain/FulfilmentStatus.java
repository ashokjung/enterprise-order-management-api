package com.ashokjung.oms.fulfilment.domain;

public enum FulfilmentStatus {
    QUEUED, PICKING, DISPATCHED, FAILED, CANCELLED;

    public boolean open() {
        return this == QUEUED || this == PICKING;
    }
}
