package com.ashokjung.oms.shared.application;

import com.ashokjung.oms.shared.domain.BusinessRuleException;

public record PageQuery(int page, int size, String sort, boolean descending) {

    public static final int MAX_SIZE = 100;

    public PageQuery {
        if (page < 0 || size < 1 || size > MAX_SIZE) {
            throw new BusinessRuleException("invalid-page", "page must be >= 0 and size between 1 and " + MAX_SIZE);
        }
        if ((long) page * size > Integer.MAX_VALUE) {
            throw new BusinessRuleException("invalid-page", "This page is too far from the start; use a filter instead");
        }
    }

    public long offset() {
        return (long) page * size;
    }
}
