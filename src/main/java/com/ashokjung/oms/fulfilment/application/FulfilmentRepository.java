package com.ashokjung.oms.fulfilment.application;

import com.ashokjung.oms.fulfilment.domain.FulfilmentTask;
import java.util.Optional;
import java.util.UUID;

public interface FulfilmentRepository {

    Optional<FulfilmentTask> find(UUID orderId);

    void add(FulfilmentTask task);

    void update(FulfilmentTask task);
}
