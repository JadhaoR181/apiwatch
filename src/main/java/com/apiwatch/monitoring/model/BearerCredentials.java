package com.apiwatch.monitoring.model;

import java.net.URI;
import java.util.function.Function;

/** Only the environment variable name lives in configuration or the request model. */
public final class BearerCredentials {
    private BearerCredentials() { }
    public static void validate(URI target, String env) {
        if (env == null) return;
        if (!env.matches("[A-Za-z_][A-Za-z0-9_]{0,127}"))
            throw new IllegalArgumentException("Invalid bearer token environment variable name.");
        if (!"https".equalsIgnoreCase(target.getScheme()) &&
                !("http".equalsIgnoreCase(target.getScheme()) && "127.0.0.1".equals(target.getHost())))
            throw new IllegalArgumentException("Bearer authentication requires HTTPS (HTTP 127.0.0.1 allowed for local testing).");
    }
    public static String resolve(MonitorRequest request) { return resolve(request, System::getenv); }
    public static String resolve(MonitorRequest request, Function<String,String> environment) {
        String name = request.bearerTokenEnv();
        if (name == null) return null;
        String token = environment.apply(name);
        if (token == null || token.length() > 8192 || !token.matches("[A-Za-z0-9._~+/-]+=*"))
            throw new IllegalArgumentException("Bearer token environment variable missing or invalid: " + name);
        return token;
    }
}
