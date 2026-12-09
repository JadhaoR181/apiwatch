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

    @Test
    void expectedStatusPasses() throws Exception {
        when(client.execute(request)).thenReturn(200);
        var result = service.check(request);
        assertTrue(result.passed());
        assertEquals(200, result.statusCode());
        assertTrue(result.elapsedMillis() >= 0);
    }

    @Test
    void otherStatusFails() throws Exception {
        when(client.execute(request)).thenReturn(503);
        var result = service.check(request);
        assertEquals(Outcome.STATUS_MISMATCH, result.outcome());
        assertEquals(503, result.statusCode());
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
