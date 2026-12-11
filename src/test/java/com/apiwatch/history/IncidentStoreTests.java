package com.apiwatch.history;
import com.apiwatch.incident.IncidentPolicy;
import com.apiwatch.monitoring.model.MonitorResult.Outcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;
import static com.apiwatch.history.HistoryStoreTests.result;
class IncidentStoreTests {
    @TempDir Path temp;
    private final HistoryStore.Scope scope=new HistoryStore.Scope("demo","local");
    @Test void opensAndResolvesAcrossRestarts() throws Exception {
        Path db=temp.resolve("incident.db");
        try(var s=new HistoryStore(db)) { for(int i=0;i<2;i++) assertEquals(IncidentPolicy.Transition.NONE,s.record(scope,"health",result(Outcome.STATUS_MISMATCH,503,5),IncidentPolicy.DEFAULT).transition()); }
        long id;
        try(var s=new HistoryStore(db)) {
            var opened=s.record(scope,"health",result(Outcome.STATUS_MISMATCH,503,5),IncidentPolicy.DEFAULT);assertEquals(IncidentPolicy.Transition.OPENED,opened.transition());id=opened.incidentId();
            assertEquals(IncidentPolicy.Transition.NONE,s.record(scope,"health",result(Outcome.STATUS_MISMATCH,503,5),IncidentPolicy.DEFAULT).transition());
            assertEquals(1,s.incidents(scope,null,"open",null,20).size());
            s.record(scope,"health",result(Outcome.PASSED,200,5));
            s.record(scope,"health",result(Outcome.INTERRUPTED,null,5));
        }
        try(var s=new HistoryStore(db)) {
            var recovered=s.record(scope,"health",result(Outcome.PASSED,200,5),IncidentPolicy.DEFAULT);assertEquals(IncidentPolicy.Transition.RESOLVED,recovered.transition());assertEquals(id,recovered.incidentId().longValue());
            assertTrue(s.incidents(scope,null,"open",null,20).isEmpty());assertNotNull(s.incidents(scope,null,"resolved",id,20).getFirst().resolvedAt());
            assertEquals(6,s.stats(scope,null,Instant.EPOCH).total());
        }
    }
    @Test void migratesVersionOneWithoutLosingHistory() throws Exception {
        Path db=temp.resolve("v1.db");
        try(var c=java.sql.DriverManager.getConnection("jdbc:sqlite:"+db);var s=c.createStatement()) {
            s.execute("CREATE TABLE checks(id INTEGER PRIMARY KEY,project TEXT NOT NULL,environment TEXT NOT NULL,monitor TEXT NOT NULL,checked_at INTEGER NOT NULL,outcome TEXT NOT NULL,status INTEGER,elapsed_ms INTEGER NOT NULL)");
            s.execute("INSERT INTO checks VALUES(1,'demo','local','health',123,'PASSED',200,10)");s.execute("PRAGMA user_version=1");
        }
        try(var s=new HistoryStore(db)) {assertEquals(1,s.history(scope,null,Instant.EPOCH,20).size());assertTrue(s.incidents(scope,null,"all",null,20).isEmpty());}
    }
    @Test void independentEnvironmentsAndReopening() throws Exception {
        try(var s=new HistoryStore(temp.resolve("scope.db"))) {
            var p=new IncidentPolicy(1,1);var other=new HistoryStore.Scope("demo","prod");
            var first=s.record(scope,"health",result(Outcome.NETWORK_ERROR,null,5),p);s.record(other,"health",result(Outcome.PASSED,200,5),p);
            assertTrue(s.incidents(other,null,"open",null,20).isEmpty());
            s.record(scope,"health",result(Outcome.PASSED,200,5),p);var second=s.record(scope,"health",result(Outcome.NETWORK_ERROR,null,5),p);
            assertNotEquals(first.incidentId(),second.incidentId());assertEquals(2,s.incidents(scope,null,"all",null,20).size());
        }
    }
}
