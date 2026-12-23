package com.ashokjung.oms.platform.web;

import com.ashokjung.oms.shared.application.PageResult;
import java.util.List;
import java.util.function.Function;

public record PageResponse<T>(List<T> items, int page, int size, long totalItems, long totalPages) {

    public PageResponse {
        items = List.copyOf(items);
    }

    public static <S, T> PageResponse<T> of(PageResult<S> result, Function<S, T> mapper) {
        long pages = (result.totalItems() + result.size() - 1) / result.size();
        return new PageResponse<>(result.items().stream().map(mapper).toList(), result.page(), result.size(), result.totalItems(), pages);
    }
}
