package com.apiwatch.monitoring;

import com.apiwatch.monitoring.client.HttpMonitorClient;
import com.apiwatch.monitoring.model.MonitorRequest;
import com.apiwatch.monitoring.model.MonitorResult.Outcome;
import com.apiwatch.monitoring.service.MonitoringService;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MonitoringServiceTests {
    private final HttpMonitorClient client = mock(HttpMonitorClient.class);
    private final MonitoringService service = new MonitoringService(client);
    private final MonitorRequest request = new MonitorRequest(
            URI.create("https://example.com"), Duration.ofSeconds(10), 200);

    @SuppressWarnings("unchecked")
    private java.net.http.HttpResponse<byte[]> response(int status) {
        java.net.http.HttpResponse<byte[]> response = mock(java.net.http.HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.headers()).thenReturn(java.net.http.HttpHeaders.of(java.util.Map.of(), (a,b) -> true));
        return response;
    }

    @Test
    void expectedStatusPasses() throws Exception {
        var httpResponse = response(200);
        when(client.execute(request)).thenReturn(httpResponse);
        var result = service.check(request);
        assertTrue(result.passed());
        assertEquals(200, result.statusCode());
        assertTrue(result.elapsedMillis() >= 0);
    }

    @Test
    void otherStatusFails() throws Exception {
        var httpResponse = response(503);
        when(client.execute(request)).thenReturn(httpResponse);
        var result = service.check(request);
        assertEquals(Outcome.STATUS_MISMATCH, result.outcome());
        assertEquals(503, result.statusCode());
    }

    @Test
    void headerAndLatencyRulesAreIndependent() {
        var headers = java.net.http.HttpHeaders.of(java.util.Map.of("Content-Type", java.util.List.of("application/json")), (a,b) -> true);
        var header = new com.apiwatch.monitoring.validation.ResponseRule.Header("content-type", "application/json");
        assertTrue(header.evaluate(100, headers, null).passed());
        assertFalse(new com.apiwatch.monitoring.validation.ResponseRule.Header("content-type", "text/plain").evaluate(100, headers, null).passed());
        var latency = new com.apiwatch.monitoring.validation.ResponseRule.Latency(100);
        assertTrue(latency.evaluate(100, headers, null).passed());
        assertFalse(latency.evaluate(101, headers, null).passed());
    }

    @Test
    void timeoutHasNoStatus() throws Exception {
        when(client.execute(request)).thenThrow(new HttpTimeoutException("test"));
        var result = service.check(request);
        assertEquals(Outcome.TIMEOUT, result.outcome());
        assertNull(result.statusCode());
    }

    @Test
    void networkFailureHasNoStatus() throws Exception {
        when(client.execute(request)).thenThrow(new IOException("test"));
        var result = service.check(request);
        assertEquals(Outcome.NETWORK_ERROR, result.outcome());
        assertNull(result.statusCode());
    }

    @Test
    void interruptFlagIsRestored() throws Exception {
        when(client.execute(request)).thenThrow(new InterruptedException());
        try {
            assertEquals(Outcome.INTERRUPTED, service.check(request).outcome());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted(); // do not leak the flag to other tests
        }
    }

    @Test
    void invalidRequestIsRejected() {
        assertThrows(IllegalArgumentException.class, () ->
                new MonitorRequest(request.target(), Duration.ZERO, 200));
        assertThrows(IllegalArgumentException.class, () ->
                new MonitorRequest(request.target(), Duration.ofSeconds(1), 999));
        assertThrows(IllegalArgumentException.class, () ->
                new MonitorRequest(URI.create("ftp://example.com"), Duration.ofSeconds(1), 200));
    }
}
