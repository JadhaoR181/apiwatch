package com.apiwatch.monitoring;

import com.apiwatch.monitoring.client.HttpMonitorClient;
import com.apiwatch.monitoring.model.MonitorRequest;
import com.apiwatch.monitoring.model.MonitorResult.Outcome;
import com.apiwatch.monitoring.service.MonitoringService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/** Real local HTTP transport; no public API or internet dependency. */
class HttpMonitorClientTests {
    private HttpServer server;
    private HttpMonitorClient client;
    private MonitoringService service;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok", exchange -> {
            try (exchange) {
                byte[] body = "healthy".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.createContext("/failure", exchange -> {
            try (exchange) { exchange.sendResponseHeaders(503, -1); }
        });
        server.createContext("/redirect", exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().set("Location", "/ok");
                exchange.sendResponseHeaders(302, -1);
            }
        });
        server.createContext("/slow", exchange -> {
            try (exchange) {
                try { Thread.sleep(1200); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
                exchange.sendResponseHeaders(200, -1);
            } catch (IOException ignored) { /* client may already have timed out */ }
        });
        server.start();
        client = new HttpMonitorClient();
        service = new MonitoringService(client);
    }

    @AfterEach
    void stopServer() {
        if (server != null) server.stop(0);
        if (client != null) client.close();
    }

    @Test
    void realGetPasses() {
        var result = service.check(request("/ok", Duration.ofSeconds(5)));
        assertEquals(Outcome.PASSED, result.outcome());
        assertEquals(200, result.statusCode());
        assertTrue(result.elapsedMillis() >= 0);
    }

    @Test
    void real503Fails() {
        assertEquals(Outcome.STATUS_MISMATCH,
                service.check(request("/failure", Duration.ofSeconds(5))).outcome());
    }

    @Test
    void redirectsAreNotFollowed() {
        var result = service.check(request("/redirect", Duration.ofSeconds(5)));
        assertEquals(302, result.statusCode());
        assertEquals(Outcome.STATUS_MISMATCH, result.outcome());
    }

    @Test
    void slowHeadersTimeOut() {
        var result = service.check(request("/slow", Duration.ofMillis(200)));
        assertEquals(Outcome.TIMEOUT, result.outcome());
        assertNull(result.statusCode());
    }

    private MonitorRequest request(String path, Duration timeout) {
        return new MonitorRequest(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path),
                timeout, 200);
    }
}
