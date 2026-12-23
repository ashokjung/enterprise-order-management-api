package com.ashokjung.oms.platform.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("oms")
public record OmsProperties(
        @DefaultValue("15m") Duration workflowTimeout,
        @DefaultValue("30m") Duration confirmationTimeout,
        @DefaultValue("10s") Duration retryDelay,
        @DefaultValue("5") int maxAttempts,
        @DefaultValue("300") int rateLimitPerMinute,
        @DefaultValue({}) List<String> corsAllowedOrigins,
        @DefaultValue("true") boolean authEnabled) {
}
