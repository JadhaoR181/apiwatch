package com.apiwatch.monitoring;
import com.apiwatch.monitoring.model.*;
import org.junit.jupiter.api.Test;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class BearerCredentialsTests {
    private MonitorRequest request(String url,String name){return new MonitorRequest(URI.create(url),Duration.ofSeconds(1),200,List.of(),MonitorRequest.Method.GET,name);}
    @Test void resolvesOnlyAtExecutionAndDoesNotIncludeSecretInRequest() {
        var r=request("https://example.com/health","APIWATCH_TOKEN");
        assertEquals("demo-secret.123",BearerCredentials.resolve(r,key->"demo-secret.123"));
        assertFalse(r.toString().contains("demo-secret.123"));
        assertNull(BearerCredentials.resolve(request("http://example.com",null),key->"ignored"));
    }
    @Test void rejectsMissingInvalidTokenAndInsecureRemoteTransport() {
        var r=request("https://example.com","TOKEN");
        assertThrows(IllegalArgumentException.class,()->BearerCredentials.resolve(r,key->null));
        var failure=assertThrows(IllegalArgumentException.class,()->BearerCredentials.resolve(r,key->"SECRET\r\nInjected: yes"));
        assertFalse(failure.getMessage().contains("SECRET"));
        assertThrows(IllegalArgumentException.class,()->request("http://example.com","TOKEN"));
        assertThrows(IllegalArgumentException.class,()->request("https://example.com","bad-name"));
        assertEquals("TOKEN",request("http://127.0.0.1:8765/health","TOKEN").bearerTokenEnv());
    }
}
