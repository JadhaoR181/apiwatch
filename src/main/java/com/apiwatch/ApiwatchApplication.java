package com.apiwatch;

import com.apiwatch.cli.ApiWatchCli;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class ApiwatchApplication {

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(ApiwatchApplication.class);
        // CLI flags belong to our command parser, not Spring's property source.
        application.setAddCommandLineProperties(false);

        int exitCode;
        try (var context = application.run(args)) {
            exitCode = context.getBean(ApiWatchCli.class).getExitCode();
        }
        // Close Spring and its resources before returning a process exit code.
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }
}
