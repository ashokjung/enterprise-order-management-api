package com.ashokjung.oms.fulfilment.domain;

import com.ashokjung.oms.fulfilment.api.FulfilmentLine;
import com.ashokjung.oms.shared.domain.ConflictException;
import java.util.List;
import java.util.UUID;

/** Warehouse work for one order. Dispatch and cancellation compete for this aggregate, so exactly one of them wins. */
public final class FulfilmentTask {

    private final UUID orderId;
    private final List<FulfilmentLine> lines;
    private final long version;
    private FulfilmentStatus status;

    public FulfilmentTask(UUID orderId, List<FulfilmentLine> lines, FulfilmentStatus status, long version) {
        this.orderId = orderId;
        this.lines = List.copyOf(lines);
        this.status = status;
        this.version = version;
    }

    public void startPicking() {
        move(FulfilmentStatus.PICKING, status == FulfilmentStatus.QUEUED);
    }

    public void dispatch() {
        move(FulfilmentStatus.DISPATCHED, status == FulfilmentStatus.PICKING);
    }

    public void fail() {
        move(FulfilmentStatus.FAILED, status.open());
    }

    public void cancel() {
        move(FulfilmentStatus.CANCELLED, status.open());
    }

    private void move(FulfilmentStatus target, boolean allowed) {
        if (!allowed) {
            throw new ConflictException("fulfilment-state", "Fulfilment cannot go from " + status + " to " + target);
        }
        status = target;
    }

    public UUID orderId() {
        return orderId;
    }

    public List<FulfilmentLine> lines() {
        return lines;
    }

    public FulfilmentStatus status() {
        return status;
    }

    public long version() {
        return version;
    }
}
