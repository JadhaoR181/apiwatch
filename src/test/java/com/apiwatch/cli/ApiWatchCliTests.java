package com.apiwatch.cli;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class ApiWatchCliTests {
    private final ApiWatchCli cli = new ApiWatchCli();

    @Test
    void noArgumentsShowsHelp() {
        assertTrue(run(0).contains("Usage:"));
    }

    @Test
    void helpAndVersionWork() {
        assertTrue(run(0, "--help").contains("check <url>"));
        assertTrue(run(0, "--version").contains("0.1.0-SNAPSHOT"));
    }

    @Test
    void validTargetIsAcceptedWithoutNetworkCall() {
        assertTrue(run(0, "check", "https://example.com").contains("not implemented yet"));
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
