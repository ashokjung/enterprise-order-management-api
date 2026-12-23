package com.ashokjung.oms.returns.domain;

import com.ashokjung.oms.shared.domain.ConflictException;
import com.ashokjung.oms.shared.domain.Money;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Goods coming back. The refund amount is fixed when the return is requested. */
public final class ReturnRequest {

    private final UUID id;
    private final UUID orderId;
    private final List<ReturnLine> lines;
    private final String reason;
    private final Money refund;
    private final Instant createdAt;
    private final long version;
    private ReturnStatus status;

    public ReturnRequest(UUID id, UUID orderId, List<ReturnLine> lines, String reason, Money refund, ReturnStatus status,
                         Instant createdAt, long version) {
        this.id = id;
        this.orderId = orderId;
        this.lines = List.copyOf(lines);
        this.reason = reason;
        this.refund = refund;
        this.status = status;
        this.createdAt = createdAt;
        this.version = version;
    }

    public void approve() {
        move(ReturnStatus.APPROVED, ReturnStatus.REQUESTED);
    }

    public void reject() {
        move(ReturnStatus.REJECTED, ReturnStatus.REQUESTED);
    }

    public void received() {
        move(ReturnStatus.RECEIVED, ReturnStatus.APPROVED);
    }

    public void refunded() {
        move(ReturnStatus.REFUNDED, ReturnStatus.RECEIVED);
    }

    private void move(ReturnStatus target, ReturnStatus from) {
        if (status != from) {
            throw new ConflictException("return-state", "A return that is " + status + " cannot become " + target);
        }
        status = target;
    }

    public UUID id() {
        return id;
    }

    public UUID orderId() {
        return orderId;
    }

    public List<ReturnLine> lines() {
        return lines;
    }

    public String reason() {
        return reason;
    }

    public Money refund() {
        return refund;
    }

    public ReturnStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public long version() {
        return version;
    }
}
