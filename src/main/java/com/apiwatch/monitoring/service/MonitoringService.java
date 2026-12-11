package com.apiwatch.monitoring.service;

import com.apiwatch.monitoring.client.*;
import com.apiwatch.monitoring.model.*;
import com.apiwatch.monitoring.model.MonitorResult.Outcome;
import com.apiwatch.monitoring.validation.*;
import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;

public class MonitoringService {
    private final HttpMonitorClient client;
    private final ObjectMapper mapper = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY).build();
    public MonitoringService(HttpMonitorClient client) { this.client = client; }

    public MonitorResult check(MonitorRequest request) {
        Instant checkedAt = Instant.now();
        long started = System.nanoTime();
        try {
            var response = client.execute(request);
            long elapsed = elapsed(started);
            int status = response.statusCode();
            boolean statusPassed = status == request.expectedStatus();
            var results = new ArrayList<AssertionResult>();
            results.add(new AssertionResult("STATUS", statusPassed,
                    "Expected " + request.expectedStatus() + "; received " + status + "."));
            JsonNode json = null;
            boolean jsonNeeded = request.rules().stream().anyMatch(ResponseRule.JsonField.class::isInstance);
            boolean identity = response.headers().allValues("Content-Encoding").stream()
                    .allMatch(value -> value.equalsIgnoreCase("identity"));
            if (jsonNeeded && identity && response.body().length > 0) {
                try { json = mapper.readTree(response.body()); }
                catch (JacksonException ignored) { /* failed JSON assertion, never print raw payload */ }
            }
            for (var rule : request.rules()) results.add(rule.evaluate(elapsed, response.headers(), json));
            boolean passed = results.stream().allMatch(AssertionResult::passed);
            Outcome outcome = passed ? Outcome.PASSED : !statusPassed ? Outcome.STATUS_MISMATCH : Outcome.ASSERTION_FAILED;
            return new MonitorResult(request, checkedAt, status, elapsed, outcome,
                    passed ? "All assertions passed." : "One or more assertions failed.", results);
        } catch (BodyTooLargeException e) {
            return failure(request, checkedAt, started, Outcome.BODY_TOO_LARGE, "Response exceeds 256 KiB.");
        } catch (HttpTimeoutException e) {
            return failure(request, checkedAt, started, Outcome.TIMEOUT, "HTTP exchange timed out.");
        } catch (IOException e) {
            return failure(request, checkedAt, started, Outcome.NETWORK_ERROR, "HTTP transport failed.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return failure(request, checkedAt, started, Outcome.INTERRUPTED, "Check interrupted.");
        }
    }
    private static long elapsed(long started) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }
    private static MonitorResult failure(MonitorRequest request, Instant checkedAt, long started,
                                         Outcome outcome, String detail) {
        return new MonitorResult(request, checkedAt, null, elapsed(started), outcome, detail, List.of());
    }
}
