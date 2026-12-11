package com.apiwatch.cli;
import com.apiwatch.monitoring.model.*;
import com.apiwatch.monitoring.validation.ResponseRule;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
/** CLI parsing is independent of network execution and output. */
record CheckOptions(MonitorRequest request, Format format) {
    enum Format { TEXT, JSON }
    static CheckOptions parseCheck(String[] args) {
        if (args.length < 2) throw new IllegalArgumentException("Usage: apiwatch check <url> [options]");
        var target = TargetUrl.parse(args[1]);
        int status = 200;
        MonitorRequest.Method method = MonitorRequest.Method.GET;
        Format format = Format.TEXT;
        int timeout = 10;
        String bearerTokenEnv = null;
        var rules = new ArrayList<ResponseRule>();
        var seen = new HashSet<String>();
        for (int i = 2; i < args.length; i += 2) {
            String flag = args[i];
            if (i + 1 >= args.length || args[i+1].startsWith("--")) throw new IllegalArgumentException("Missing option value.");
            String value = args[i+1];
            if (!flag.equals("--expect-header") && !flag.equals("--expect-json") && !seen.add(flag))
                throw new IllegalArgumentException("Duplicate option.");
            switch (flag) {
                case "--method" -> {
                    try { method = MonitorRequest.Method.valueOf(value.toUpperCase(java.util.Locale.ROOT)); }
                    catch (IllegalArgumentException e) { throw new IllegalArgumentException("Method must be GET or HEAD."); }
                }
                case "--format" -> {
                    try { format = Format.valueOf(value.toUpperCase(java.util.Locale.ROOT)); }
                    catch (IllegalArgumentException e) { throw new IllegalArgumentException("Format must be text or json."); }
                }
                case "--bearer-token-env" -> bearerTokenEnv = value;
                case "--expect-status" -> status = number(value, 100, 599);
                case "--timeout" -> timeout = number(value, 1, 120);
                case "--max-latency" -> rules.add(new ResponseRule.Latency(number(value, 1, 120000)));
                case "--expect-header" -> { var pair = pair(value); rules.add(new ResponseRule.Header(pair[0], pair[1])); }
                case "--expect-json" -> { var pair = pair(value); rules.add(new ResponseRule.JsonField(pair[0], pair[1])); }
                default -> throw new IllegalArgumentException("Unknown check option. Use --help.");
            }
            if (rules.size() > 32) throw new IllegalArgumentException("At most 32 additional assertions are supported.");
        }
        return new CheckOptions(new MonitorRequest(target, Duration.ofSeconds(timeout), status, rules, method, bearerTokenEnv), format);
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
}
