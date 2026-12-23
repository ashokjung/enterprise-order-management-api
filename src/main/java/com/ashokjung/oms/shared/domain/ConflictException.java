package com.ashokjung.oms.shared.domain;

/** The request conflicts with the current state of the resource. Maps to HTTP 409. */
public class ConflictException extends DomainException {

    private static final long serialVersionUID = 1L;

    public ConflictException(String code, String message) {
        super(code, message);
    }
}
