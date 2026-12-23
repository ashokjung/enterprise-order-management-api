package com.ashokjung.oms.support;

import com.ashokjung.oms.shared.application.TransactionRunner;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Rolls every table back when the outermost unit of work fails, like a database would. */
public final class InMemoryTransactions implements TransactionRunner {

    private final List<Map<Object, Object>> tables = new ArrayList<>();
    private boolean active;

    @SuppressWarnings("unchecked")
    <K, V> Map<K, V> table() {
        Map<Object, Object> table = new LinkedHashMap<>();
        tables.add(table);
        return (Map<K, V>) table;
    }

    public boolean active() {
        return active;
    }

    @Override
    public <T> T call(Supplier<T> work) {
        if (active) {
            return work.get();
        }
        List<Map<Object, Object>> before = tables.stream().map(t -> (Map<Object, Object>) new LinkedHashMap<>(t)).toList();
        active = true;
        try {
            return work.get();
        } catch (RuntimeException e) {
            for (int i = 0; i < before.size(); i++) {
                tables.get(i).clear();
                tables.get(i).putAll(before.get(i));
            }
            throw e;
        } finally {
            active = false;
        }
    }
}
