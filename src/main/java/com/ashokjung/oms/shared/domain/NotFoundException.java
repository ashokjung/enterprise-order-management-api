package com.ashokjung.oms.shared.domain;

/** The resource does not exist, or the caller must not learn that it exists. Maps to HTTP 404. */
public class NotFoundException extends DomainException {

    private static final long serialVersionUID = 1L;

    public NotFoundException(String resource, Object id) {
        super("not-found", resource + " " + id + " was not found");
    }
}
