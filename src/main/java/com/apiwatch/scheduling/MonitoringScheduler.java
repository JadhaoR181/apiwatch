package com.apiwatch.scheduling;

import com.apiwatch.config.ProjectConfig.SavedMonitor;
import com.apiwatch.monitoring.model.MonitorResult;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;

/** One fixed-delay task per monitor; no overlapping checks for the same monitor. */
public final class MonitoringScheduler {
    private final Function<SavedMonitor,MonitorResult> check;
    private final BiConsumer<SavedMonitor,MonitorResult> publish;
    private final Consumer<SavedMonitor> unexpectedFailure;
    public MonitoringScheduler(Function<SavedMonitor,MonitorResult> check,
            BiConsumer<SavedMonitor,MonitorResult> publish, Consumer<SavedMonitor> unexpectedFailure) {
        this.check=check; this.publish=publish; this.unexpectedFailure=unexpectedFailure;
    }
    public record Summary(int passed,int failed,boolean interrupted) { }
    /** cycles=0 means run until interrupted; intervalOverride=0 uses each monitor's configuration. */
    public Summary run(List<SavedMonitor> monitors,int workers,int cycles,int intervalOverride) {
        if (monitors.isEmpty() || workers<1 || workers>16 || cycles<0 || cycles>10000 || intervalOverride<0 || intervalOverride>86400) throw new IllegalArgumentException("Invalid scheduler settings.");
        var executor = new ScheduledThreadPoolExecutor(Math.min(workers,monitors.size()));
        executor.setRemoveOnCancelPolicy(true);
        executor.setContinueExistingPeriodicTasksAfterShutdownPolicy(false);
        executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        var completed = new CountDownLatch(monitors.size());
        var passed = new AtomicInteger(); var failed = new AtomicInteger(); var interrupted = new AtomicBoolean();
        Thread owner=Thread.currentThread();
        Thread hook=new Thread(()->{ executor.shutdownNow(); owner.interrupt(); awaitTermination(executor); },"apiwatch-shutdown");
        Runtime.getRuntime().addShutdownHook(hook);
        try {
            for (var monitor:monitors) {
                int interval=intervalOverride==0?monitor.intervalSeconds():intervalOverride;
                var remaining = new AtomicInteger(cycles);
                executor.scheduleWithFixedDelay(()->{
                    if (cycles>0 && remaining.get()<=0) return;
                    boolean counted=false;
                    try {
                        var result=check.apply(monitor);
                        if(result.outcome()==MonitorResult.Outcome.INTERRUPTED) { interrupted.set(true); owner.interrupt(); }
                        else if(result.passed()) passed.incrementAndGet(); else failed.incrementAndGet();
                        counted=true;
                        publish.accept(monitor,result);
                    } catch(RuntimeException e) {
                        if(!counted) failed.incrementAndGet();
                        try { unexpectedFailure.accept(monitor); } catch(RuntimeException ignored) { /* preserve periodic execution */ }
                    } finally { if(cycles>0 && remaining.decrementAndGet()==0) completed.countDown(); }
                },0,interval,TimeUnit.SECONDS);
            }
            completed.await();
        } catch(InterruptedException e) { interrupted.set(true); }
        finally {
            executor.shutdownNow(); awaitTermination(executor);
            try { Runtime.getRuntime().removeShutdownHook(hook); } catch(IllegalStateException ignored) { }
        }
        if(interrupted.get()) Thread.currentThread().interrupt();
        return new Summary(passed.get(),failed.get(),interrupted.get());
    }
    private static void awaitTermination(ExecutorService executor) {
        try { executor.awaitTermination(5,TimeUnit.SECONDS); }
        catch(InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
