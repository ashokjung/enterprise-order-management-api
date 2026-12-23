package com.ashokjung.oms.order.adapter;

import com.ashokjung.oms.order.application.OrderTimeouts;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class OrderTimeoutJob {

    private static final Logger LOG = LoggerFactory.getLogger(OrderTimeoutJob.class);

    private final OrderTimeouts timeouts;
    private final Counter timedOut;

    OrderTimeoutJob(OrderTimeouts timeouts, MeterRegistry metrics) {
        this.timeouts = timeouts;
        this.timedOut = Counter.builder("oms.orders.timedout")
                .description("Orders cancelled because their workflow or confirmation timed out").register(metrics);
    }

    @Scheduled(fixedDelayString = "${oms.timeout-check-interval:1m}")
    void run() {
        List<UUID> cancelled = timeouts.sweep((id, e) -> LOG.warn("Could not recover order {}: {}", id, e.toString()));
        if (!cancelled.isEmpty()) {
            timedOut.increment(cancelled.size());
            LOG.warn("Cancelled after a timeout: {}", cancelled);
        }
    }
}
