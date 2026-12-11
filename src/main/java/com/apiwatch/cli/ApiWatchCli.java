package com.apiwatch.cli;

import com.apiwatch.monitoring.service.MonitoringService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import java.io.PrintStream;

@Component
public class ApiWatchCli implements CommandLineRunner {
    private static final String VERSION = ApiWatchVersion.VALUE;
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
        if (ProjectCommands.supports(args[0])) return new ProjectCommands(monitoringService).execute(args, out, err);
        if (!args[0].equals("check")) return usageError(err, "Unknown command or extra arguments. Use --help.");
        if (args.length == 2 && args[1].equals("--help")) { printCheckHelp(out); return 0; }
        CheckOptions options;
        try { options = CheckOptions.parseCheck(args); com.apiwatch.monitoring.model.BearerCredentials.resolve(options.request()); }
        catch (IllegalArgumentException e) { return usageError(err, e.getMessage()); }
        var result = monitoringService.check(options.request());
        ResultFormatter.print(result, options.format(), out);
        return switch (result.outcome()) {
            case PASSED -> 0;
            case INTERRUPTED -> 3;
            default -> 1;
        };
    }
    private void printHelp(PrintStream out) {
        out.println("APIWatch v" + VERSION);
        out.println("API Monitoring and Reliability Platform");
        out.println("Commands: check <url>, check --help, --help, --version");
        printCheckHelp(out);
        ProjectCommands.help(out);
    }
    private void printCheckHelp(PrintStream out) {
        out.println("""
                Usage: apiwatch check <url> [options]
                  --bearer-token-env <name>  Token read from environment
                  --method <GET|HEAD>       Default GET
                  --format <text|json>      Default text
                  --expect-status <100-599>  Default 200
                  --timeout <seconds>        1-120; default 10
                  --max-latency <ms>         1-120000, full HTTP exchange
                  --expect-header <name=value>  Exact value, repeatable
                  --expect-json <pointer=value>  Scalar text comparison, repeatable
                  --help
                  --version
                """);
    }
    private int usageError(PrintStream err, String message) { err.println("Error: " + message); return 2; }
}
