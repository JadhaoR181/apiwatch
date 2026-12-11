package com.apiwatch.cli;
import com.apiwatch.monitoring.model.MonitorResult;
import java.io.PrintStream;
import java.util.LinkedHashMap;
import tools.jackson.databind.json.JsonMapper;
/** Whitelist output fields; do not serialize the request or raw HTTP response. */
final class ResultFormatter {
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    static void print(MonitorResult result, CheckOptions.Format format, PrintStream out) {
        if (format == CheckOptions.Format.TEXT) { printText(result, out); return; }
        var data = new LinkedHashMap<String, Object>();
        data.put("version", ApiWatchVersion.VALUE);
        data.put("target", safeTarget(result.request().target()));
        data.put("method", result.request().method().name());
        data.put("checkedAt", result.checkedAt().toString());
        data.put("expectedStatus", result.request().expectedStatus());
        data.put("statusCode", result.statusCode());
        data.put("elapsedMillis", result.elapsedMillis());
        data.put("outcome", result.outcome().name());
        data.put("passed", result.passed());
        data.put("detail", result.detail());
        data.put("assertions", result.assertions());
        out.println(MAPPER.writeValueAsString(data));
    }
    static void printText(MonitorResult result, PrintStream out) {
        out.println("APIWatch v" + ApiWatchVersion.VALUE);
        out.println("Target URL      : " + safeTarget(result.request().target()));
        out.println("Method          : " + result.request().method());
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
}
