package com.apiwatch.cli;

import com.apiwatch.config.ProjectConfig;
import com.apiwatch.history.HistoryStore;
import java.io.PrintStream;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;

final class HistoryCommands {
    static final Set<String> COMMANDS=Set.of("history","status","report");
    private HistoryCommands() { }
    static Instant since(String value) {
        if(value==null) return Instant.EPOCH;
        if(!value.matches("[1-9][0-9]{0,5}[mhd]")) throw new IllegalArgumentException("Use --last 30m, 24h or 7d.");
        long n=Long.parseLong(value.substring(0,value.length()-1));
        long seconds=n*switch(value.charAt(value.length()-1)) {case 'm'->60L;case 'h'->3600L;default->86400L;};
        return Instant.now().minusSeconds(seconds);
    }
    static int execute(String command,Map<String,String> o,ProjectConfig config,HistoryStore store,PrintStream out) throws SQLException {
        var scope=new HistoryStore.Scope(config.project(),config.environment());
        String name=o.get("--monitor");
        if(command.equals("report") && !o.getOrDefault("--format","text").equals("text")) {
            var since=since(o.getOrDefault("--last","24h"));
            ReportExporter.print(scope,name,since,store.stats(scope,name,since),o.get("--format"),out);return 0;
        }
        out.printf("Project: %s | Environment: %s%n",scope.project(),scope.environment());
        if(command.equals("status")) {
            if(name!=null && config.monitors().stream().noneMatch(m -> m.name().equals(name))) throw new IllegalArgumentException("Unknown monitor name.");
            for(var monitor:config.monitors()) {
                if(name!=null && !name.equals(monitor.name())) continue;
                var rows=store.history(scope,monitor.name(),Instant.EPOCH,1);
                if(rows.isEmpty()) out.printf("%s | %s | NO_DATA%n",monitor.name(),monitor.enabled()?"enabled":"disabled");
                else {out.printf("%s | ",monitor.enabled()?"enabled":"disabled");print(rows.getFirst(),out);}
            }
        } else if(command.equals("history")) {
            int limit=com.apiwatch.config.ConfigStore.quantity(o.getOrDefault("--limit","20"),"",1,1000);
            var rows=store.history(scope,name,since(o.get("--last")),limit);
            for(var row:rows) print(row,out);
            out.printf("%d check(s)%n",rows.size());
        } else {
            var s=store.stats(scope,name,since(o.getOrDefault("--last","24h")));
            out.printf(Locale.ROOT,"Checks: %d | Passed: %d | Failed: %d%n",s.total(),s.passed(),s.total()-s.passed());
            out.println("Check success rate: "+(s.total()==0?"N/A":String.format(Locale.ROOT,"%.2f%%",s.successRate())));
            out.printf(Locale.ROOT,"HTTP latency samples: %d | Average: %s | P95: %s%n",s.httpSamples(),s.averageMillis()==null?"N/A":String.format(Locale.ROOT,"%.2f ms",s.averageMillis()),s.p95Millis()==null?"N/A":s.p95Millis()+" ms");
        }
        return 0;
    }
    private static void print(HistoryStore.Entry row,PrintStream out) {
        out.printf("%s | %s | %s | HTTP %s | %d ms%n",row.checkedAt(),row.monitor(),row.outcome(),row.status()==null?"N/A":row.status(),row.elapsedMillis());
    }
}
