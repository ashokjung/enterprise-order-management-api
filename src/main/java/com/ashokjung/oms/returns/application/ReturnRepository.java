package com.ashokjung.oms.returns.application;

import com.ashokjung.oms.returns.domain.ReturnRequest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReturnRepository {

    /** Serialises return requests for one order until the transaction ends. */
    void lockOrder(UUID orderId);

    Optional<ReturnRequest> findById(UUID id);

    List<ReturnRequest> findByOrder(UUID orderId);

    void add(ReturnRequest request);

    void update(ReturnRequest request);
}
