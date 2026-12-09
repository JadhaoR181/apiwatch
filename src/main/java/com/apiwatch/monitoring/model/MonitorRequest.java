package com.apiwatch.monitoring.model;

import java.net.URI;
import java.time.Duration;

/** Immutable input to the monitoring engine. */
public record MonitorRequest(URI target, Duration timeout, int expectedStatus) {
    public MonitorRequest {
        TargetUrl.validate(target);
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("Timeout must be positive.");
        }
        if (expectedStatus < 100 || expectedStatus > 599) {
            throw new IllegalArgumentException("Expected HTTP status must be 100-599.");
        }
    }
}
