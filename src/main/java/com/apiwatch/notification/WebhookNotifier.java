package com.apiwatch.notification;

import com.apiwatch.history.HistoryStore;
import com.apiwatch.monitoring.model.TargetUrl;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.*;
import tools.jackson.databind.json.JsonMapper;

/** Opt-in generic JSON webhook. No redirects, no response payload retained. */
public final class WebhookNotifier implements AutoCloseable {
    private final URI target;
    private final HttpClient client;
    public WebhookNotifier(String url) {
        try { target=TargetUrl.parse(url==null?"":url); }
        catch(IllegalArgumentException e) { throw new IllegalArgumentException("Webhook URL missing or invalid."); }
        if(!target.getScheme().equalsIgnoreCase("https") && !(target.getScheme().equalsIgnoreCase("http") && target.getHost().equals("127.0.0.1")))
            throw new IllegalArgumentException("Webhook requires HTTPS (HTTP loopback allowed for tests).");
        client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
    }
    public boolean send(HistoryStore.Scope scope,HistoryStore.Notification n) throws InterruptedException {
        var json=JsonMapper.builder().build().writeValueAsString(Map.of("eventId",scope.project()+":"+scope.environment()+":"+n.id(),"incidentId",n.incidentId(),"project",scope.project(),"environment",scope.environment(),"monitor",n.monitor(),"transition",n.transition(),"createdAt",n.createdAt().toString()));
        var request=HttpRequest.newBuilder(target).timeout(Duration.ofSeconds(5)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(json)).build();
        var future=client.sendAsync(request,HttpResponse.BodyHandlers.discarding());
        try {int code=future.get(5,TimeUnit.SECONDS).statusCode();return code>=200 && code<300;}
        catch(ExecutionException|TimeoutException e){future.cancel(true);return false;}
        catch(InterruptedException e){future.cancel(true);throw e;}
    }
    @Override public void close(){client.shutdownNow();}
}
