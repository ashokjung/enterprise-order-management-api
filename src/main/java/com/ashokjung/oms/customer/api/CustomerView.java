package com.ashokjung.oms.customer.api;

import java.util.UUID;

public record CustomerView(UUID id, String subject, String name, String email, boolean active) {
}
