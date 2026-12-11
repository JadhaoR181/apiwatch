package com.apiwatch.monitoring.model;

import com.apiwatch.monitoring.validation.AssertionResult;
import java.time.Instant;
import java.util.List;

/** No response body or header values are retained in the public result. */
public record MonitorResult(MonitorRequest request, Instant checkedAt,
                            Integer statusCode, long elapsedMillis,
                            Outcome outcome, String detail, List<AssertionResult> assertions) {
    public MonitorResult { assertions = List.copyOf(assertions); }
    public enum Outcome {
        PASSED, STATUS_MISMATCH, ASSERTION_FAILED, BODY_TOO_LARGE,
        TIMEOUT, NETWORK_ERROR, INTERRUPTED
    }
    public boolean passed() { return outcome == Outcome.PASSED; }
}
