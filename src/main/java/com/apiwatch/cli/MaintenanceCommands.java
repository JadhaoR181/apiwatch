package com.apiwatch.cli;

import com.apiwatch.config.*;
import com.apiwatch.history.*;
import com.apiwatch.monitoring.model.BearerCredentials;
import java.io.*;
import java.nio.file.*;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

final class MaintenanceCommands {
    private MaintenanceCommands() { }
    static int execute(String[] args,PrintStream out) throws IOException,SQLException {
        if(args[0].equals("doctor")) {
            var o=ProjectCommands.options(args,1,Set.of("--config","--env"));
            var f=ProjectCommands.file(o);var c=ConfigStore.load(f,o.get("--env"));
            out.printf("APIWatch %s | Java %s | recommended runtime: Java 21%n",ApiWatchVersion.VALUE,Runtime.version());
            out.printf("Configuration OK: %s / %s%n",c.project(),c.environment());
            boolean ok=true;
            for(var m:c.monitors()) if(m.enabled() && m.request().bearerTokenEnv()!=null) {
                try { BearerCredentials.resolve(m.request()); out.println(m.name()+" | bearer token available"); }
                catch(IllegalArgumentException e) {out.println(m.name()+" | bearer token missing or invalid");ok=false;}
            }
            if(c.webhookEnv()!=null) {
                try(var notifier=new com.apiwatch.notification.WebhookNotifier(System.getenv(c.webhookEnv()))) {out.println("Webhook URL configured (not contacted).");}
                catch(IllegalArgumentException e){out.println("Webhook URL missing or invalid.");ok=false;}
            }
            var db=HistoryStore.databaseFor(f);
            out.println(Files.exists(db)?"History database exists (not modified).":"History database not yet created.");
            out.println("No network checks performed.");return ok?0:2;
        }
        var o=ProjectCommands.options(args,1,Set.of("--config","--env","--keep-days","--confirm"));
        int days=ConfigStore.quantity(o.getOrDefault("--keep-days","30"),"",1,3650);
        if(o.containsKey("--confirm") && !o.get("--confirm").equals("true"))throw new IllegalArgumentException("Use --confirm true to delete eligible checks.");
        boolean confirm=o.containsKey("--confirm");
        var f=ProjectCommands.file(o);var c=ConfigStore.load(f,o.get("--env"));var db=HistoryStore.databaseFor(f);
        if(!Files.exists(db)){out.println("No history database; nothing to prune.");return 0;}
        try(var lock=confirm?WriterLock.acquire(db):null;var store=new HistoryStore(db)) {
            long count=store.prune(new HistoryStore.Scope(c.project(),c.environment()),Instant.now().minus(days,ChronoUnit.DAYS),confirm);
            out.printf("%s: %d check(s). Latest checks and incident evidence preserved.%n",confirm?"Deleted":"Dry run, eligible",count);
            if(!confirm)out.println("Use --confirm true to apply. Back up the database first.");
        }
        return 0;
    }
}
