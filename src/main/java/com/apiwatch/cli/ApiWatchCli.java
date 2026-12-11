package com.apiwatch.cli;

import com.apiwatch.monitoring.model.*;
import com.apiwatch.monitoring.service.MonitoringService;
import com.apiwatch.monitoring.validation.ResponseRule;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import java.io.PrintStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;

@Component
public class ApiWatchCli implements CommandLineRunner {
    private static final String VERSION = "0.3.0-SNAPSHOT";
    private final MonitoringService monitoringService;
    private int exitCode;
    public ApiWatchCli(MonitoringService monitoringService) { this.monitoringService = monitoringService; }
    @Override public void run(String... args) { exitCode = execute(args, System.out, System.err); }
    public int getExitCode() { return exitCode; }
    int execute(String[] args, PrintStream out, PrintStream err) {
        if (args.length == 0 || (args.length == 1 && args[0].equals("--help"))) {
            printHelp(out); return 0;
        }
        if (args.length == 1 && args[0].equals("--version")) { out.println("APIWatch v" + VERSION); return 0; }
        if (!args[0].equals("check")) return usageError(err, "Unknown command or extra arguments. Use --help.");
        MonitorRequest request;
        try { request = parseCheck(args); }
        catch (IllegalArgumentException e) { return usageError(err, e.getMessage()); }
        var result = monitoringService.check(request);
        printResult(result, out);
        return switch (result.outcome()) {
            case PASSED -> 0;
            case INTERRUPTED -> 3;
            default -> 1;
        };
    }
    private static MonitorRequest parseCheck(String[] args) {
        if (args.length < 2) throw new IllegalArgumentException("Usage: apiwatch check <url> [options]");
        var target = TargetUrl.parse(args[1]);
        int status = 200;
        int timeout = 10;
        var rules = new ArrayList<ResponseRule>();
        var seen = new HashSet<String>();
        for (int i = 2; i < args.length; i += 2) {
            String flag = args[i];
            if (i + 1 >= args.length || args[i+1].startsWith("--")) throw new IllegalArgumentException("Missing option value.");
            String value = args[i+1];
            if (!flag.equals("--expect-header") && !flag.equals("--expect-json") && !seen.add(flag))
                throw new IllegalArgumentException("Duplicate option.");
            switch (flag) {
                case "--expect-status" -> status = number(value, 100, 599);
                case "--timeout" -> timeout = number(value, 1, 120);
                case "--max-latency" -> rules.add(new ResponseRule.Latency(number(value, 1, 120000)));
                case "--expect-header" -> { var pair = pair(value); rules.add(new ResponseRule.Header(pair[0], pair[1])); }
                case "--expect-json" -> { var pair = pair(value); rules.add(new ResponseRule.JsonField(pair[0], pair[1])); }
                default -> throw new IllegalArgumentException("Unknown check option. Use --help.");
            }
            if (rules.size() > 32) throw new IllegalArgumentException("At most 32 additional assertions are supported.");
        }
        return new MonitorRequest(target, Duration.ofSeconds(timeout), status, rules);
    }
    private static int number(String value, int min, int max) {
        try { int number = Integer.parseInt(value); if (number >= min && number <= max) return number; }
        catch (NumberFormatException ignored) { }
        throw new IllegalArgumentException("Expected integer in range " + min + "-" + max + ".");
    }
    private static String[] pair(String value) {
        int index = value.indexOf('=');
        if (index <= 0) throw new IllegalArgumentException("Expected name=value.");
        return new String[]{value.substring(0, index), value.substring(index+1)};
    }
    private void printHelp(PrintStream out) {
        out.println("APIWatch v" + VERSION);
        out.println("""
                Usage: apiwatch check <url> [options]
                  --expect-status <100-599>  Default 200
                  --timeout <seconds>        1-120; default 10
                  --max-latency <ms>         1-120000, full HTTP exchange
                  --expect-header <name=value>  Exact value, repeatable
                  --expect-json <pointer=value>  Scalar text comparison, repeatable
                  --help
                  --version
                """);
    }
    private void printResult(MonitorResult result, PrintStream out) {
        out.println("APIWatch v" + VERSION);
        out.println("Target URL      : " + safeTarget(result.request().target()));
        out.println("Method          : GET");
        out.println("Checked at (UTC): " + result.checkedAt());
        out.println("Expected status : " + result.request().expectedStatus());
        out.println("HTTP status     : " + (result.statusCode() == null ? "N/A" : result.statusCode()));
        out.println("Elapsed time    : " + result.elapsedMillis() + " ms (full exchange on success)");
        out.println("Outcome         : " + result.outcome());
        out.println("Detail          : " + result.detail());
        for (var assertion : result.assertions()) out.println((assertion.passed() ? "[PASS] " : "[FAIL] ") + assertion.rule() + ": " + assertion.detail());
        out.println(result.passed() ? "CHECK PASSED" : "CHECK FAILED");
    }
    private static String safeTarget(java.net.URI uri) {
        return uri.getScheme() + "://" + uri.getRawAuthority() + (uri.getRawPath() == null ? "" : uri.getRawPath())
                + (uri.getRawQuery() == null ? "" : "?[redacted]");
    }
    private int usageError(PrintStream err, String message) { err.println("Error: " + message); return 2; }
}
