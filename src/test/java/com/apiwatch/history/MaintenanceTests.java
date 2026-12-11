package com.apiwatch.history;
import com.apiwatch.incident.IncidentPolicy;
import com.apiwatch.monitoring.model.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.net.URI;
import java.nio.file.Path;
import java.time.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class MaintenanceTests {
    @TempDir Path temp;
    private MonitorResult result(Instant time,boolean pass) {return new MonitorResult(new MonitorRequest(URI.create("http://127.0.0.1"),Duration.ofSeconds(1),200),time,pass?200:503,5,pass?MonitorResult.Outcome.PASSED:MonitorResult.Outcome.STATUS_MISMATCH,"test",List.of());}
    @Test void writerLockIsExclusiveAndReusable() throws Exception {
        var path=temp.resolve("db.sqlite3");
        try(var first=WriterLock.acquire(path)){assertThrows(IllegalArgumentException.class,()->WriterLock.acquire(path));}
        try(var second=WriterLock.acquire(path)){assertNotNull(second);}
    }
    @Test void prunePreservesIncidentEvidenceLatestRowsAndOtherScopes() throws Exception {
        var scope=new HistoryStore.Scope("demo","local");var other=new HistoryStore.Scope("demo","staging");
        Instant old=Instant.now().minus(Duration.ofDays(60)), cutoff=Instant.now().minus(Duration.ofDays(30));
        try(var db=new HistoryStore(temp.resolve("db.sqlite3"))) {
            var policy=new IncidentPolicy(1,1);
            db.record(scope,"health",result(old,true),policy); // eligible
            db.record(scope,"health",result(old.plusSeconds(1),false),policy); // opening evidence
            db.record(scope,"health",result(old.plusSeconds(2),true),policy); // resolving evidence
            db.record(scope,"health",result(old.plusSeconds(3),true),policy); // latest
            db.record(other,"health",result(old,true),policy);db.record(other,"health",result(old.plusSeconds(1),true),policy);
            assertEquals(1,db.prune(scope,cutoff,false));assertEquals(4,db.stats(scope,null,Instant.EPOCH).total());
            assertEquals(1,db.prune(scope,cutoff,true));assertEquals(3,db.stats(scope,null,Instant.EPOCH).total());
            assertEquals(2,db.stats(other,null,Instant.EPOCH).total());assertEquals(1,db.incidents(scope,null,"resolved",null,10).size());assertEquals(0,db.prune(scope,cutoff,true));
        }
    }
}
