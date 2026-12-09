package com.apiwatch.cli;

import com.apiwatch.monitoring.model.TargetUrl;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.io.PrintStream;
import java.net.URI;

@Component
public class ApiWatchCli implements CommandLineRunner {
    private static final String VERSION = "0.1.0-SNAPSHOT";
    private int exitCode;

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
                  check <url>    Validate a target URL (prototype)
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
        out.println("Command    : check");
        out.println("Target URL : " + target);
        out.println("HTTP monitoring is not implemented yet.");
        return 0;
    }

    private int usageError(PrintStream err, String message) {
        err.println("Error: " + message);
        return 2;
    }
}
