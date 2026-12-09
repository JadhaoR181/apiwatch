package com.apiwatch.monitoring.model;

import java.time.Instant;

/** Null statusCode means no usable HTTP response was observed. */
public record MonitorResult(MonitorRequest request, Instant checkedAt,
                            Integer statusCode, long elapsedMillis,
                            Outcome outcome, String detail) {
    public enum Outcome {
        PASSED, STATUS_MISMATCH, TIMEOUT, NETWORK_ERROR, INTERRUPTED
    }

    public boolean passed() {
        return outcome == Outcome.PASSED;
    }
}
