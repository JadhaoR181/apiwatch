package com.apiwatch.cli;
import com.apiwatch.config.*;
import com.apiwatch.history.HistoryStore;
import com.apiwatch.notification.WebhookNotifier;
import java.io.*;
import java.sql.SQLException;
import java.util.Set;

final class NotificationCommands {
    static int execute(String[] args,PrintStream out,PrintStream err) throws IOException,SQLException {
        if(args.length<2 || !Set.of("pending","flush").contains(args[1]))throw new IllegalArgumentException("Usage: notify pending|flush [--config file] [--env name]");
        var o=ProjectCommands.options(args,2,Set.of("--config","--env","--limit"));
        var f=ProjectCommands.file(o);var c=ConfigStore.load(f,o.get("--env"));
        if(c.webhookEnv()==null)throw new IllegalArgumentException("Configure notifications.webhook-env first.");
        int limit=ConfigStore.quantity(o.getOrDefault("--limit","20"),"",1,100);
        var scope=new HistoryStore.Scope(c.project(),c.environment());
        try(var lock=args[1].equals("flush") ? com.apiwatch.history.WriterLock.acquire(HistoryStore.databaseFor(f)) : null;
            var store=new HistoryStore(HistoryStore.databaseFor(f))) {
            if(args[1].equals("pending")) {var rows=store.pending(scope,c.webhookEnv(),null,limit);for(var n:rows)out.printf("Event %d | incident %d | %s | %s | attempts %d%n",n.id(),n.incidentId(),n.monitor(),n.transition(),n.attempts());out.printf("%d pending event(s)%n",rows.size());return 0;}
            return deliver(store,scope,c,null,limit,out,err)?0:1;
        }
    }
    // Serialize delivery within a process; network I/O occurs after the database commit.
    static synchronized boolean deliver(HistoryStore store,HistoryStore.Scope scope,ProjectConfig c,Long incidentId,int limit,PrintStream out,PrintStream err) throws SQLException {
        if(c.webhookEnv()==null)return true;
        var rows=store.pending(scope,c.webhookEnv(),incidentId,limit);
        if(rows.isEmpty())return true;
        try(var notifier=new WebhookNotifier(System.getenv(c.webhookEnv()))) {
            for(var n:rows) {
                boolean delivered=notifier.send(scope,n);store.markAttempt(n.id(),delivered);
                if(!delivered){err.printf("Notification %d pending: delivery failed. Use notify flush.%n",n.id());return false;}
                out.printf("Notification %d delivered.%n",n.id());
            }return true;
        }catch(IllegalArgumentException e){err.println("Notification pending: webhook environment variable missing or invalid.");return false;}
        catch(InterruptedException e){Thread.currentThread().interrupt();return false;}
    }
    static void onEvent(HistoryStore.Event event,HistoryStore store,HistoryStore.Scope scope,ProjectConfig c,PrintStream out,PrintStream err) throws SQLException {
        if(event.incidentId()!=null && c.webhookEnv()!=null) deliver(store,scope,c,event.incidentId(),2,out,err);
    }
}
