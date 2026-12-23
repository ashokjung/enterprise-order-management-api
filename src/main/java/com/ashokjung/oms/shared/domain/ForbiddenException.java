package com.ashokjung.oms.shared.domain;

/** The caller is known but lacks permission. Maps to HTTP 403. */
public class ForbiddenException extends DomainException {

    private static final long serialVersionUID = 1L;

    public ForbiddenException(String message) {
        super("forbidden", message);
    }
}
