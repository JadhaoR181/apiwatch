package com.apiwatch.cli;
import java.io.IOException;
import java.util.Properties;
/** Maven filters the version resource at build time: no duplicated version constant. */
final class ApiWatchVersion {
    static final String VALUE = load();
    private static String load() {
        try (var input = ApiWatchVersion.class.getResourceAsStream("/apiwatch-version.properties")) {
            if (input == null) return "development";
            var properties = new Properties();
            properties.load(input);
            String version = properties.getProperty("version", "development");
            return version.startsWith("@") ? "development" : version;
        } catch (IOException e) { throw new IllegalStateException("Cannot load application version.", e); }
    }
}
