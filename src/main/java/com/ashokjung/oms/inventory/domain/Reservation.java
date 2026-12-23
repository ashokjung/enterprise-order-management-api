package com.ashokjung.oms.inventory.domain;

import java.util.UUID;

public record Reservation(UUID orderId, String sku, int quantity, ReservationStatus status) {
}
