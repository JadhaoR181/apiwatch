package com.apiwatch.history;
import com.apiwatch.incident.IncidentPolicy;
import com.apiwatch.monitoring.model.MonitorResult.Outcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;
import static com.apiwatch.history.HistoryStoreTests.result;
class NotificationStoreTests {
    @TempDir Path temp;
    @Test void queueSurvivesRestartAndTracksDelivery() throws Exception {
        var scope=new HistoryStore.Scope("demo","local");var path=temp.resolve("queue.db");var policy=new IncidentPolicy(1,1);
        try(var s=new HistoryStore(path)) {
            s.record(scope,"health",result(Outcome.STATUS_MISMATCH,503,5),policy,"WEBHOOK");
            s.record(scope,"health",result(Outcome.STATUS_MISMATCH,503,5),policy,"WEBHOOK");
            var rows=s.pending(scope,"WEBHOOK",null,20);assertEquals(1,rows.size());s.markAttempt(rows.getFirst().id(),false);
        }
        try(var s=new HistoryStore(path)) {
            var first=s.pending(scope,"WEBHOOK",null,20).getFirst();assertEquals(1,first.attempts());s.markAttempt(first.id(),true);
            s.record(scope,"health",result(Outcome.PASSED,200,5),policy,"WEBHOOK");
            var rows=s.pending(scope,"WEBHOOK",null,20);assertEquals(1,rows.size());assertEquals("RESOLVED",rows.getFirst().transition());assertTrue(s.pending(scope,"OTHER",null,20).isEmpty());
        }
    }
    @Test void disabledNotificationsDoNotQueueEvents() throws Exception {
        var scope=new HistoryStore.Scope("demo","local");
        try(var s=new HistoryStore(temp.resolve("disabled.db"))) {
            s.record(scope,"health",result(Outcome.NETWORK_ERROR,null,5),new IncidentPolicy(1,1));assertTrue(s.pending(scope,"WEBHOOK",null,20).isEmpty());
        }
    }
}
