package com.apiwatch.history;
import com.apiwatch.monitoring.model.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.net.URI;
import java.time.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class HistoryStoreTests {
    @TempDir Path temp;
    static final HistoryStore.Scope SCOPE=new HistoryStore.Scope("demo","local");
    static MonitorResult result(MonitorResult.Outcome outcome,Integer code,long ms) {
        return new MonitorResult(new MonitorRequest(URI.create("http://localhost/health"),Duration.ofSeconds(5),200),Instant.now(),code,ms,outcome,"test",List.of());
    }
    @Test void persistsAndScopesAcrossReopen() throws Exception {
        Path db=temp.resolve("history.db");
        try(var s=new HistoryStore(db)) {s.record(SCOPE,"health",result(MonitorResult.Outcome.PASSED,200,20));s.record(new HistoryStore.Scope("demo","prod"),"health",result(MonitorResult.Outcome.STATUS_MISMATCH,503,30));}
        try(var s=new HistoryStore(db)) {var rows=s.history(SCOPE,"health",Instant.EPOCH,10);assertEquals(1,rows.size());assertEquals(200,rows.getFirst().status());assertTrue(s.history(SCOPE,"other",Instant.EPOCH,10).isEmpty());}
    }
    @Test void computesExactP95AndExcludesTransportFailuresFromLatency() throws Exception {
        try(var s=new HistoryStore(temp.resolve("stats.db"))) {
            for(int i=1;i<=20;i++)s.record(SCOPE,"health",result(MonitorResult.Outcome.PASSED,200,i));
            s.record(SCOPE,"health",result(MonitorResult.Outcome.NETWORK_ERROR,null,1000));
            s.record(SCOPE,"health",result(MonitorResult.Outcome.INTERRUPTED,null,1000));
            var stats=s.stats(SCOPE,null,Instant.EPOCH);assertEquals(21,stats.total());assertEquals(20,stats.passed());assertEquals(20,stats.httpSamples());assertEquals(10.5,stats.averageMillis(),0.001);assertEquals(19L,stats.p95Millis().longValue());
            assertEquals(0,s.stats(SCOPE,null,Instant.now().plusSeconds(10)).total());
        }
    }
    @Test void emptyStatisticsAndLimit() throws Exception {
        try(var s=new HistoryStore(temp.resolve("empty.db"))) {
            var stats=s.stats(SCOPE,null,Instant.EPOCH);assertEquals(0,stats.total());assertNull(stats.averageMillis());assertNull(stats.p95Millis());
            assertThrows(IllegalArgumentException.class,()->s.history(SCOPE,null,Instant.EPOCH,0));
        }
    }
    @Test void concurrentWritesAreSerialized() throws Exception {
        try(var s=new HistoryStore(temp.resolve("concurrent.db"));var executor=java.util.concurrent.Executors.newFixedThreadPool(4)) {
            var futures=new java.util.ArrayList<java.util.concurrent.Future<?>>();
            for(int i=0;i<20;i++)futures.add(executor.submit(()->{s.record(SCOPE,"health",result(MonitorResult.Outcome.PASSED,200,1));return null;}));
            for(var f:futures)f.get();assertEquals(20,s.stats(SCOPE,null,Instant.EPOCH).total());
        }
    }
}
