package com.apiwatch.cli;
import com.apiwatch.config.*;
import com.apiwatch.history.HistoryStore;
import java.io.*;
import java.sql.SQLException;
import java.util.*;

final class IncidentCommands {
    private IncidentCommands() { }
    static int execute(String[] args,PrintStream out) throws IOException,SQLException {
        if(args.length<2)throw new IllegalArgumentException("Usage: apiwatch incidents list|show");
        if(args[1].equals("--help")){help(out);return 0;}
        boolean show=args[1].equals("show");
        if(!show && !args[1].equals("list"))throw new IllegalArgumentException("Unknown incidents subcommand.");
        Long id=null;
        if(show){if(args.length<3)throw new IllegalArgumentException("Incident ID required.");
            try{id=Long.valueOf(args[2]);if(id<1)throw new NumberFormatException();}catch(NumberFormatException e){throw new IllegalArgumentException("Invalid incident ID.");}}
        var o=ProjectCommands.options(args,show?3:2,show?Set.of("--config","--env"):Set.of("--config","--env","--monitor","--status","--limit"));
        var file=ProjectCommands.file(o);var c=ConfigStore.load(file,o.get("--env"));
        try(var store=new HistoryStore(HistoryStore.databaseFor(file))) {
            var rows=store.incidents(new HistoryStore.Scope(c.project(),c.environment()),o.get("--monitor"),o.getOrDefault("--status","all"),id,show?1:ConfigStore.quantity(o.getOrDefault("--limit","20"),"",1,1000));
            if(show && rows.isEmpty())throw new IllegalArgumentException("Incident not found in selected project/environment.");
            out.printf("Project: %s | Environment: %s%n",c.project(),c.environment());
            for(var r:rows) {
                out.printf("Incident %d | %s | %s | opened %s | resolved %s%n",r.id(),r.monitor(),r.resolvedAt()==null?"OPEN":"RESOLVED",r.openedAt(),r.resolvedAt()==null?"-":r.resolvedAt());
                out.printf("  Opening failure: %s | HTTP %s%n",r.openingOutcome(),r.openingStatus()==null?"N/A":r.openingStatus());
                if(show)out.printf("  Opening check ID: %d | Resolving check ID: %s%n",r.openingCheckId(),r.resolvingCheckId()==null?"-":r.resolvingCheckId());
            }
            out.printf("%d incident(s)%n",rows.size());return 0;
        }
    }
    static void help(PrintStream out) {out.println("  incidents list [--status all|open|resolved] [--monitor name] [--limit 20] [--env name] [--config file]\n  incidents show <id> [--env name] [--config file]");}
    static void printEvent(HistoryStore.Event event,String monitor,PrintStream out) {
        if(event.transition()!=com.apiwatch.incident.IncidentPolicy.Transition.NONE)
            out.printf("INCIDENT %s | ID %d | %s%n",event.transition(),event.incidentId(),monitor);
    }
}
