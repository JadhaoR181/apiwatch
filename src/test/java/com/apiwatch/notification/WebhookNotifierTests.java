package com.apiwatch.notification;
import com.apiwatch.history.HistoryStore;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
class WebhookNotifierTests {
    @Test void sendsPostAndRejectsNonSuccess() throws Exception {
        var body=new AtomicReference<String>();var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/ok",e->{body.set(e.getRequestMethod()+" "+new String(e.getRequestBody().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));e.sendResponseHeaders(204,-1);e.close();});
        server.createContext("/fail",e->{e.getRequestBody().readAllBytes();e.sendResponseHeaders(503,-1);e.close();});server.start();
        var scope=new HistoryStore.Scope("demo","local");var event=new HistoryStore.Notification(1,2,"health","OPENED",Instant.EPOCH,0);
        try {
            String base="http://127.0.0.1:"+server.getAddress().getPort();
            try(var n=new WebhookNotifier(base+"/ok")){assertTrue(n.send(scope,event));assertTrue(body.get().startsWith("POST "));assertTrue(body.get().contains("OPENED"));}
            try(var n=new WebhookNotifier(base+"/fail")){assertFalse(n.send(scope,event));}
        } finally {server.stop(0);}
    }
    @Test void rejectsPlainHttpRemoteAndEmbeddedCredentials(){assertThrows(IllegalArgumentException.class,()->new WebhookNotifier("http://example.com/webhook"));assertThrows(IllegalArgumentException.class,()->new WebhookNotifier("https://a:b@example.com/"));}
}
