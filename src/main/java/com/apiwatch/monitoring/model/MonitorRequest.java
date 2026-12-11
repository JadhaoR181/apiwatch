package com.apiwatch.monitoring.model;

import com.apiwatch.monitoring.validation.ResponseRule;
import java.net.URI;
import java.time.Duration;
import java.util.List;

/** Immutable check configuration; independent of the terminal. */
public record MonitorRequest(URI target, Duration timeout, int expectedStatus,
                             List<ResponseRule> rules, Method method, String bearerTokenEnv) {
    public MonitorRequest {
        TargetUrl.validate(target);
        BearerCredentials.validate(target, bearerTokenEnv);
        if (timeout == null || timeout.isZero() || timeout.isNegative()
                || timeout.compareTo(Duration.ofSeconds(120)) > 0) {
            throw new IllegalArgumentException("Timeout must be positive and at most 120 seconds.");
        }
        if (expectedStatus < 100 || expectedStatus > 599) {
            throw new IllegalArgumentException("Expected HTTP status must be 100-599.");
        }
        rules = List.copyOf(rules);
        if (method == null) throw new IllegalArgumentException("HTTP method is required.");
        if (method == Method.HEAD && rules.stream().anyMatch(ResponseRule.JsonField.class::isInstance))
            throw new IllegalArgumentException("HEAD does not support JSON body assertions.");
    }
    public enum Method { GET, HEAD }
    public MonitorRequest(URI target, Duration timeout, int expectedStatus, List<ResponseRule> rules, Method method) {
        this(target, timeout, expectedStatus, rules, method, null);
    }
    public MonitorRequest(URI target, Duration timeout, int expectedStatus, List<ResponseRule> rules) {
        this(target, timeout, expectedStatus, rules, Method.GET);
    }
    public MonitorRequest(URI target, Duration timeout, int expectedStatus) {
        this(target, timeout, expectedStatus, List.of(), Method.GET);
    }
}
