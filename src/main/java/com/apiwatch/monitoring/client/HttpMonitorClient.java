package com.apiwatch.monitoring.client;

import com.apiwatch.monitoring.model.MonitorRequest;
import java.io.IOException;
import java.net.http.*;
import java.time.Duration;
import java.util.concurrent.*;

/** A bounded HTTP exchange, with redirects disabled and a body-inclusive deadline. */
public class HttpMonitorClient implements AutoCloseable {
    public static final int MAX_BODY_BYTES = 256 * 1024;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).build();

    public HttpResponse<byte[]> execute(MonitorRequest request)
            throws IOException, InterruptedException {
        var builder = HttpRequest.newBuilder(request.target())
                .timeout(request.timeout())
                .header("User-Agent", "APIWatch")
                .header("Accept-Encoding", "identity")
                .method(request.method().name(), HttpRequest.BodyPublishers.noBody());
        String token = com.apiwatch.monitoring.model.BearerCredentials.resolve(request);
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var httpRequest = builder.build();
        long started = System.nanoTime();
        var future = client.sendAsync(httpRequest, info -> new BoundedBodySubscriber(MAX_BODY_BYTES));
        try {
            long remaining = Math.max(0, request.timeout().toNanos() - (System.nanoTime() - started));
            return future.get(remaining, TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new HttpTimeoutException("HTTP exchange deadline exceeded.");
        } catch (InterruptedException e) {
            future.cancel(true);
            throw e;
        } catch (ExecutionException e) {
            // HttpClient can wrap subscriber exceptions in an IOException.
            for (Throwable cause = e.getCause(); cause != null; cause = cause.getCause()) {
                if (cause instanceof BodyTooLargeException limit) throw limit;
                if (cause instanceof HttpTimeoutException timeout) throw timeout;
            }
            if (e.getCause() instanceof IOException io) throw io;
            throw new IOException("HTTP exchange failed.", e.getCause());
        }
    }
    @Override public void close() { client.shutdownNow(); }
}
