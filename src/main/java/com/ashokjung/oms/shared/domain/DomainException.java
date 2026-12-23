package com.ashokjung.oms.shared.domain;

/** Base type for expected failures. The code is stable and part of the public error contract. */
public abstract class DomainException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String code;

    protected DomainException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
