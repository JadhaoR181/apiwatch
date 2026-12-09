package com.apiwatch.monitoring.service;

import com.apiwatch.monitoring.client.HttpMonitorClient;
import com.apiwatch.monitoring.model.MonitorRequest;
import com.apiwatch.monitoring.model.MonitorResult;
import com.apiwatch.monitoring.model.MonitorResult.Outcome;

import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

/** Business logic: classify an HTTP observation without printing to the CLI. */
public class MonitoringService {
    private final HttpMonitorClient client;

    public MonitoringService(HttpMonitorClient client) {
        this.client = client;
    }

    public MonitorResult check(MonitorRequest request) {
        Instant checkedAt = Instant.now();
        long started = System.nanoTime();
        try {
            int status = client.execute(request);
            boolean passed = status == request.expectedStatus();
            return result(request, checkedAt, status, started,
                    passed ? Outcome.PASSED : Outcome.STATUS_MISMATCH,
                    passed ? "Expected HTTP status received."
                           : "Expected " + request.expectedStatus() + ", received " + status + ".");
        } catch (HttpTimeoutException e) {
            return result(request, checkedAt, null, started, Outcome.TIMEOUT, "HTTP request timed out.");
        } catch (IOException e) {
            return result(request, checkedAt, null, started, Outcome.NETWORK_ERROR,
                    "HTTP transport failed (" + e.getClass().getSimpleName() + ").");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return result(request, checkedAt, null, started, Outcome.INTERRUPTED, "Check interrupted.");
        }
    }

    private MonitorResult result(MonitorRequest request, Instant checkedAt, Integer status,
                                 long started, Outcome outcome, String detail) {
        long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        return new MonitorResult(request, checkedAt, status, elapsed, outcome, detail);
    }
}
