package com.apiwatch.cli;

import com.apiwatch.monitoring.model.MonitorRequest;
import com.apiwatch.monitoring.model.MonitorResult;
import com.apiwatch.monitoring.model.MonitorResult.Outcome;
import com.apiwatch.monitoring.service.MonitoringService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ApiWatchCliTests {
    private final MonitoringService service = mock(MonitoringService.class);
    private final ApiWatchCli cli = new ApiWatchCli(service);

    @Test
    void noArgumentsShowsHelp() {
        assertTrue(run(0).contains("Usage:"));
    }

    @Test
    void helpAndVersionWork() {
        assertTrue(run(0, "--help").contains("check <url>"));
        assertNotEquals("development", ApiWatchVersion.VALUE);
        assertTrue(run(0, "--version").contains(ApiWatchVersion.VALUE));
    }

    @Test
    void validTargetInvokesServiceAndPrintsSuccess() {
        stub(200, Outcome.PASSED);
        assertTrue(run(0, "check", "https://example.com").contains("CHECK PASSED"));
        verify(service).check(any(MonitorRequest.class));
    }

    @Test
    void failedCheckReturnsNonZero() {
        stub(503, Outcome.STATUS_MISMATCH);
        assertTrue(run(1, "check", "https://example.com").contains("STATUS_MISMATCH"));
    }

    @Test
    void networkFailureHasNoHttpStatus() {
        stub(null, Outcome.NETWORK_ERROR);
        assertTrue(run(1, "check", "https://example.com").contains("N/A"));
    }

    @Test
    void interruptedCheckReturnsThree() {
        stub(null, Outcome.INTERRUPTED);
        assertTrue(run(3, "check", "https://example.com").contains("INTERRUPTED"));
    }

    @Test
    void optionsArePassedToService() {
        stub(201, Outcome.PASSED);
        run(0, "check", "https://example.com", "--expect-status", "201", "--timeout", "3", "--max-latency", "500");
        verify(service).check(argThat(r -> r.expectedStatus() == 201 && r.timeout().toSeconds() == 3 && r.rules().size() == 1));
    }
    @Test
    void invalidOptionsDoNotInvokeNetwork() {
        run(2, "check", "https://example.com", "--timeout", "0");
        run(2, "check", "https://example.com", "--timeout", "2", "--timeout", "3");
        run(2, "check", "https://example.com", "--expect-header", "broken");
        run(2, "check", "https://example.com", "--max-latency");
        verifyNoInteractions(service);
    }
    @Test
    void headAndJsonOutputWork() throws Exception {
        stub(200, Outcome.PASSED);
        String output = run(0, "check", "https://example.com/?secret=hidden", "--method", "HEAD", "--format", "json");
        var json = tools.jackson.databind.json.JsonMapper.builder().build().readTree(output);
        assertEquals("HEAD", json.get("method").asText());
        assertTrue(json.get("passed").asBoolean());
        assertFalse(output.contains("secret=hidden"));
        verify(service).check(argThat(r -> r.method() == MonitorRequest.Method.HEAD));
    }
    @Test
    void commandHelpAndIncompatibleOptions() {
        assertTrue(run(0, "check", "--help").contains("--format"));
        run(2, "check", "https://example.com", "--method", "POST");
        run(2, "check", "https://example.com", "--method", "HEAD", "--expect-json", "status=UP");
        run(2, "check", "https://example.com", "--format", "xml");
        verifyNoInteractions(service);
    }
    private void stub(Integer status, Outcome outcome) {
        when(service.check(any(MonitorRequest.class))).thenAnswer(invocation ->
                new MonitorResult(invocation.getArgument(0), Instant.now(), status, 123, outcome, "test", java.util.List.of()));
    }

    @Test
    void invalidArgumentCountsAndUnknownCommandsAreRejected() {
        run(2, "check");
        run(2, "check", "https://example.com", "extra");
        run(2, "random");
        run(2, "--help", "extra");
        run(2, "--version", "extra");
    }

    @ParameterizedTest
    @ValueSource(strings = {"invalid-url", "ftp://example.com", "http:///path",
            "https://user:pass@example.com", "https://example.com/#fragment",
            "http://localhost:99999", "http://localhost:0", "http://exa mple.com"})
    void invalidUrlsAreRejected(String url) {
        assertTrue(run(2, "check", url).contains("Error:"));
        verifyNoInteractions(service);
    }

    private String run(int expectedCode, String... args) {
        var stdout = new ByteArrayOutputStream();
        var stderr = new ByteArrayOutputStream();
        try (var out = new PrintStream(stdout, true, StandardCharsets.UTF_8);
             var err = new PrintStream(stderr, true, StandardCharsets.UTF_8)) {
            assertEquals(expectedCode, cli.execute(args, out, err));
        }
        return stdout.toString(StandardCharsets.UTF_8) + stderr.toString(StandardCharsets.UTF_8);
    }
}
