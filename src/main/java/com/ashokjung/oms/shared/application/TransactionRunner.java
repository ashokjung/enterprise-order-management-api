package com.ashokjung.oms.shared.application;

import java.util.function.Supplier;

/** Port for transaction boundaries, so use cases state them explicitly without depending on Spring. */
public interface TransactionRunner {

    <T> T call(Supplier<T> work);

    default void run(Runnable work) {
        call(() -> {
            work.run();
            return null;
        });
    }
}
