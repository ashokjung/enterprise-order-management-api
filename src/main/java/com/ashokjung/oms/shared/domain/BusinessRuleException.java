package com.ashokjung.oms.shared.domain;

/** The request is well formed but breaks a business rule. Maps to HTTP 422. */
public class BusinessRuleException extends DomainException {

    private static final long serialVersionUID = 1L;

    public BusinessRuleException(String code, String message) {
        super(code, message);
    }
}
