package com.apiwatch.scheduling;
import com.apiwatch.config.ProjectConfig.SavedMonitor;
import com.apiwatch.monitoring.model.*;
import org.junit.jupiter.api.Test;
import java.net.URI;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;
class MonitoringSchedulerTests {
    private SavedMonitor monitor(String n) { return new SavedMonitor(n,new MonitorRequest(URI.create("http://localhost/health"),Duration.ofSeconds(1),200),1,true); }
    private MonitorResult result(SavedMonitor m,boolean ok) { return new MonitorResult(m.request(),Instant.now(),ok?200:503,10,ok?MonitorResult.Outcome.PASSED:MonitorResult.Outcome.STATUS_MISMATCH,"test",List.of()); }
    @Test void finiteCyclesContinueAfterFailure() {
        var calls=new AtomicInteger(); var emitted=new AtomicInteger(); var active=new AtomicInteger(); var peak=new AtomicInteger();
        var s=new MonitoringScheduler(m->{int count=active.incrementAndGet(); peak.accumulateAndGet(count,Math::max); try {return result(m,calls.incrementAndGet()>1);} finally {active.decrementAndGet();}},(m,r)->emitted.incrementAndGet(),m->fail("Unexpected error"));
        var summary=assertTimeoutPreemptively(Duration.ofSeconds(8),()->s.run(List.of(monitor("a")),2,3,1));
        assertEquals(2,summary.passed()); assertEquals(1,summary.failed()); assertEquals(3,emitted.get()); assertEquals(1,peak.get()); assertFalse(summary.interrupted());
    }
    @Test void monitorsCanRunConcurrently() {
        var barrier=new CyclicBarrier(2);
        var s=new MonitoringScheduler(m->{try {barrier.await(3,TimeUnit.SECONDS);} catch(Exception e){throw new IllegalStateException(e);} return result(m,true);},(m,r)->{},m->{});
        var summary=assertTimeoutPreemptively(Duration.ofSeconds(8),()->s.run(List.of(monitor("a"),monitor("b")),2,1,1));
        assertEquals(2,summary.passed()); assertEquals(0,summary.failed());
    }
    @Test void unexpectedFailureDoesNotStopNextCheck() {
        var calls=new AtomicInteger(); var errors=new AtomicInteger();
        var s=new MonitoringScheduler(m->{if(calls.incrementAndGet()==1) throw new IllegalStateException(); return result(m,true);},(m,r)->{},m->errors.incrementAndGet());
        var summary=assertTimeoutPreemptively(Duration.ofSeconds(8),()->s.run(List.of(monitor("a")),1,2,1));
        assertEquals(1,summary.passed()); assertEquals(1,summary.failed()); assertEquals(1,errors.get());
    }
}
