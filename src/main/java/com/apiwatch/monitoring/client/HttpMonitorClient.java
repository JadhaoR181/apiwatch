package com.apiwatch.monitoring.client;

import com.apiwatch.monitoring.model.MonitorRequest;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** JDK HTTP transport. No Spring or terminal-output dependency. */
public class HttpMonitorClient implements AutoCloseable {
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public int execute(MonitorRequest request) throws IOException, InterruptedException {
        HttpRequest httpRequest = HttpRequest.newBuilder(request.target())
                .timeout(request.timeout())
                .header("User-Agent", "APIWatch/0.2")
                .GET()
                .build();

        // This sprint observes status/headers, not full response bodies.
        // Close the stream immediately; never buffer an arbitrary response in memory.
        HttpResponse<InputStream> response = client.send(httpRequest,
                HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream body = response.body()) {
            return response.statusCode();
        }
    }

    @Override
    public void close() {
        client.close();
    }
}
