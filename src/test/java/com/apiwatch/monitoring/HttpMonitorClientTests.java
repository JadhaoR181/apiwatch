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
        server.createContext("/json", exchange -> {
            try (exchange) {
                byte[] body = "{\"status\":\"UP\",\"data\":{\"ready\":true}}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.createContext("/malformed", exchange -> {
            try (exchange) {
                byte[] body = "{broken".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.createContext("/large", exchange -> {
            try (exchange) {
                byte[] body = new byte[256 * 1024 + 1];
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            } catch (IOException ignored) { }
        });
        server.createContext("/slow-body", exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders(200, 2);
                exchange.getResponseBody().write('a');
                exchange.getResponseBody().flush();
                try { Thread.sleep(1200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
                exchange.getResponseBody().write('b');
            } catch (IOException ignored) { }
        });
        server.createContext("/head", exchange -> {
            try (exchange) { exchange.sendResponseHeaders(exchange.getRequestMethod().equals("HEAD") ? 204 : 405, -1); }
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

    @Test
    void validatesMultipleRules() {
        var base = request("/json", Duration.ofSeconds(5));
        var result = service.check(new MonitorRequest(base.target(), base.timeout(), 200, java.util.List.of(
                new com.apiwatch.monitoring.validation.ResponseRule.Header("content-type", "application/json"),
                new com.apiwatch.monitoring.validation.ResponseRule.JsonField("/data/ready", "true"),
                new com.apiwatch.monitoring.validation.ResponseRule.Latency(5000))));
        assertEquals(Outcome.PASSED, result.outcome());
        assertEquals(4, result.assertions().size());
    }
    @Test
    void bodyLimitIsEnforced() {
        assertEquals(Outcome.BODY_TOO_LARGE, service.check(request("/large", Duration.ofSeconds(5))).outcome());
    }
    @Test
    void bodyDeadlineIsEnforced() {
        assertEquals(Outcome.TIMEOUT, service.check(request("/slow-body", Duration.ofMillis(250))).outcome());
    }
    @Test
    void incorrectJsonFailsDespite200() {
        var base = request("/json", Duration.ofSeconds(5));
        var result = service.check(new MonitorRequest(base.target(), base.timeout(), 200, java.util.List.of(
                new com.apiwatch.monitoring.validation.ResponseRule.JsonField("status", "DOWN"))));
        assertEquals(Outcome.ASSERTION_FAILED, result.outcome());
        assertEquals(200, result.statusCode());
    }
    @Test
    void headIsSentOnWire() {
        var base = request("/head", Duration.ofSeconds(5));
        assertEquals(Outcome.PASSED, service.check(new MonitorRequest(base.target(), base.timeout(), 204,
                java.util.List.of(), MonitorRequest.Method.HEAD)).outcome());
    }
    @Test
    void invalidJsonFailsWithoutCrashing() {
        var base = request("/malformed", Duration.ofSeconds(5));
        var result = service.check(new MonitorRequest(base.target(), base.timeout(), 200, java.util.List.of(
                new com.apiwatch.monitoring.validation.ResponseRule.JsonField("status", "UP"))));
        assertEquals(Outcome.ASSERTION_FAILED, result.outcome());
    }
    private MonitorRequest request(String path, Duration timeout) {
        return new MonitorRequest(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path),
                timeout, 200);
    }
}
