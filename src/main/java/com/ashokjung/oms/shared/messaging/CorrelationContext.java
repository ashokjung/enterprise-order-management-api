package com.ashokjung.oms.shared.messaging;

import java.util.UUID;

/** Correlation and causation ids of the work running on the current thread. */
public final class CorrelationContext {

    private static final ThreadLocal<Ids> CURRENT = new ThreadLocal<>();

    private CorrelationContext() {
    }

    public record Ids(String correlationId, String causationId) {
    }

    public static Ids current() {
        Ids ids = CURRENT.get();
        return ids != null ? ids : new Ids(UUID.randomUUID().toString(), null);
    }

    public static void runWith(String correlationId, String causationId, Runnable work) {
        Ids previous = CURRENT.get();
        CURRENT.set(new Ids(correlationId, causationId));
        try {
            work.run();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }
}
