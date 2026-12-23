package com.ashokjung.oms.inventory.application;

import com.ashokjung.oms.inventory.domain.Reservation;
import com.ashokjung.oms.inventory.domain.ReservationStatus;
import com.ashokjung.oms.inventory.domain.StockLevel;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StockRepository {

    Optional<StockLevel> find(String sku);

    /** Atomically reserves only if enough is available. This one statement is what prevents overselling. */
    boolean tryReserve(String sku, int quantity);

    void unreserve(String sku, int quantity);

    void commitReserved(String sku, int quantity);

    /** Adds (or removes) stock on hand, creating the record if needed; false when it would drop below reserved. */
    boolean adjust(String sku, int delta);

    void addReservation(Reservation reservation);

    /** Locks the order's reservations until the transaction ends, in SKU order. */
    List<Reservation> lockReservations(UUID orderId);

    void markReservations(UUID orderId, ReservationStatus status);
}
