package com.ashokjung.oms.platform.persistence;

import org.springframework.dao.OptimisticLockingFailureException;

/** Detects that a row changed between the read that produced a domain object and the write of its new state. */
public final class Versions {

    private Versions() {
    }

    public static void requireSame(long expected, Long actual, Object id) {
        if (actual == null || actual != expected) {
            throw new OptimisticLockingFailureException(id + " was changed by someone else");
        }
    }
}
