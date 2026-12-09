package com.apiwatch.cli;

import com.apiwatch.monitoring.model.TargetUrl;
import com.apiwatch.monitoring.model.MonitorRequest;
import com.apiwatch.monitoring.model.MonitorResult;
import com.apiwatch.monitoring.service.MonitoringService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.io.PrintStream;
import java.net.URI;
import java.time.Duration;

@Component
public class ApiWatchCli implements CommandLineRunner {
    private static final String VERSION = "0.2.0-SNAPSHOT";
    private final MonitoringService monitoringService;
    private int exitCode;

    // Spring injects the service through this constructor.
    public ApiWatchCli(MonitoringService monitoringService) {
        this.monitoringService = monitoringService;
    }

    @Override
    public void run(String... args) {
        exitCode = execute(args, System.out, System.err);
    }

    public int getExitCode() {
        return exitCode;
    }

    // Separate command execution from Spring startup so it can be unit tested.
    int execute(String[] args, PrintStream out, PrintStream err) {
        if (args.length == 0) {
            printHelp(out);
            return 0;
        }
        return switch (args[0]) {
            case "--help" -> {
                if (args.length != 1) yield usageError(err, "--help takes no arguments.");
                printHelp(out);
                yield 0;
            }
            case "--version" -> {
                if (args.length != 1) yield usageError(err, "--version takes no arguments.");
                out.println("APIWatch v" + VERSION);
                yield 0;
            }
            case "check" -> handleCheck(args, out, err);
            default -> usageError(err, "Unknown command. Use --help.");
        };
    }

    private void printHelp(PrintStream out) {
        out.println("APIWatch v" + VERSION);
        out.println("API Monitoring and Reliability Platform");
        out.println("""

                Usage: apiwatch <command> [options]

                Available commands:
                  check <url>    Execute a single HTTP GET check
                  --help         Display available commands
                  --version      Display application version
                """);
    }

    private int handleCheck(String[] args, PrintStream out, PrintStream err) {
        if (args.length != 2) {
            return usageError(err, "Usage: apiwatch check <url>");
        }
        URI target;
        try {
            target = TargetUrl.parse(args[1]);
        } catch (IllegalArgumentException e) {
            return usageError(err, e.getMessage());
        }
        var request = new MonitorRequest(target, Duration.ofSeconds(10), 200);
        MonitorResult result = monitoringService.check(request);
        printResult(result, out);
        return switch (result.outcome()) {
            case PASSED -> 0;
            case STATUS_MISMATCH, TIMEOUT, NETWORK_ERROR -> 1;
            case INTERRUPTED -> 3;
        };
    }

    private void printResult(MonitorResult result, PrintStream out) {
        out.println("APIWatch v" + VERSION);
        out.println("Target URL      : " + result.request().target());
        out.println("Method          : GET");
        out.println("Checked at (UTC): " + result.checkedAt());
        out.println("Expected status : " + result.request().expectedStatus());
        out.println("HTTP status     : " + (result.statusCode() == null ? "N/A" : result.statusCode()));
        out.println("Elapsed time    : " + result.elapsedMillis() + " ms (headers only)");
        out.println("Outcome         : " + result.outcome());
        out.println("Detail          : " + result.detail());
        out.println(result.passed() ? "CHECK PASSED" : "CHECK FAILED");
    }

    private int usageError(PrintStream err, String message) {
        err.println("Error: " + message);
        return 2;
    }
}
