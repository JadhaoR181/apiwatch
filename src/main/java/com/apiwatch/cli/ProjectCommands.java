package com.apiwatch.cli;

import com.apiwatch.config.*;
import com.apiwatch.monitoring.service.MonitoringService;
import com.apiwatch.monitoring.model.MonitorResult;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.sql.SQLException;
import com.apiwatch.history.HistoryStore;
import java.util.concurrent.atomic.AtomicBoolean;

/** Repository-local monitor configuration and one-shot execution. */
final class ProjectCommands {
    private final MonitoringService service;
    ProjectCommands(MonitoringService service) { this.service = service; }
    static boolean supports(String command) { return Set.of("init", "validate", "monitor", "run", "start", "history", "status", "report", "incidents", "notify", "import", "compare", "drift", "doctor", "prune").contains(command); }
    int execute(String[] args, PrintStream out, PrintStream err) {
        try {
            String command = args[0];
            if (args.length == 2 && args[1].equals("--help")) { help(out); return 0; }
            if(Set.of("doctor","prune").contains(command))return MaintenanceCommands.execute(args,out);
            if(Set.of("import","compare","drift").contains(command))return IntegrationCommands.execute(args,service,out,err);
            if(command.equals("notify")) return NotificationCommands.execute(args,out,err);
            if(command.equals("incidents")) return IncidentCommands.execute(args,out);
            if (command.equals("monitor")) return monitor(args,out);
            Set<String> allowed = switch(command) {
                case "init" -> Set.of("--config");
                case "validate" -> Set.of("--config","--env");
                case "history" -> Set.of("--config","--env","--monitor","--last","--limit");
                case "status" -> Set.of("--config","--env","--monitor");
                case "report" -> Set.of("--config","--env","--monitor","--last","--format");
                case "run" -> Set.of("--config","--env","--monitor");
                case "start" -> Set.of("--config","--env","--monitor","--workers","--cycles","--interval","--ui");
                default -> throw new IllegalArgumentException("Unknown project command.");
            };
            var options = options(args,1,allowed);
            Path file = file(options);
            if (command.equals("init")) { ConfigStore.init(file); out.println("Created configuration. Edit apiwatch.yml before monitoring real services."); return 0; }
            var config = ConfigStore.load(file,options.get("--env"));
            if (command.equals("validate")) { out.printf("Configuration valid: %s / %s (%d monitors)%n",config.project(),config.environment(),config.monitors().size()); return 0; }
            try(var lock=Set.of("run","start").contains(command)?com.apiwatch.history.WriterLock.acquire(HistoryStore.databaseFor(file)):null;
                var store=new HistoryStore(HistoryStore.databaseFor(file))) {
            if(HistoryCommands.COMMANDS.contains(command)) return HistoryCommands.execute(command,options,config,store,out);
            var scope=new HistoryStore.Scope(config.project(),config.environment());
            var selected = select(config,options.get("--monitor"));
            for(var m:selected) com.apiwatch.monitoring.model.BearerCredentials.resolve(m.request());
            out.printf("Project: %s | Environment: %s%n",config.project(),config.environment());
            if (command.equals("start")) {
                int workers = ConfigStore.quantity(options.getOrDefault("--workers","4"),"",1,16);
                int cycles = options.containsKey("--cycles") ? ConfigStore.quantity(options.get("--cycles"),"",1,10000) : 0;
                int interval = options.containsKey("--interval") ? ConfigStore.quantity(options.get("--interval"),"s",1,86400) : 0;
                boolean live=LiveDashboard.enabled(options.getOrDefault("--ui","auto"),out);
                out.printf("Monitoring %d endpoint(s) | workers: %d | Ctrl+C to stop%n",selected.size(),workers);
                try(var dashboard=live?new LiveDashboard(config,selected,workers,out):null) {
                var events=live?dashboard.events():out;
                var errors=live?dashboard.events():err;
                var storageFailed=new AtomicBoolean();
                Thread owner=Thread.currentThread();
                var scheduler = new com.apiwatch.scheduling.MonitoringScheduler(
                        m -> {
                            var result=service.check(m.request());
                            try { var event=store.record(scope,m.name(),result,config.incidentPolicy(),config.webhookEnv()); synchronized(events) { IncidentCommands.printEvent(event,m.name(),events); } NotificationCommands.onEvent(event,store,scope,config,events,errors); }
                            catch(SQLException e) { storageFailed.set(true); owner.interrupt(); throw new IllegalStateException("History write failed",e); }
                            return result;
                        },
                        (m,r) -> { if(live) dashboard.update(m,r); else synchronized(out) { printResult(m,r,out); } },
                        m -> { if(live) dashboard.failure(m); else synchronized(out) { out.println(m.name() + " | INTERNAL_ERROR"); } });
                var summary = scheduler.run(selected,workers,cycles,interval);
                if(live) dashboard.close();
                out.printf("Checks completed | Passed: %d | Failed: %d%n",summary.passed(),summary.failed());
                if(storageFailed.get()) { err.println("Error: History write failed; monitoring stopped."); return 2; }
                return summary.interrupted() ? 3 : summary.failed()>0 ? 1 : 0;
                }
            }
            int failures = 0;
            for (var monitor : selected) {
                var result = service.check(monitor.request());
                var event=store.record(scope,monitor.name(),result,config.incidentPolicy(),config.webhookEnv());
                IncidentCommands.printEvent(event,monitor.name(),out);
                NotificationCommands.onEvent(event,store,scope,config,out,err);
                printResult(monitor,result,out);
                if (result.outcome() == MonitorResult.Outcome.INTERRUPTED) return 3;
                if (!result.passed()) failures++;
            }
            out.printf("Checks: %d | Passed: %d | Failed: %d%n",selected.size(),selected.size()-failures,failures);
            return failures == 0 ? 0 : 1;
            }
        } catch (FileAlreadyExistsException e) { err.println("Error: Configuration already exists; not overwritten."); return 2; }
        catch (SQLException e) { err.println("Error: SQLite history unavailable. Check database path, permissions and schema."); return 2; }
        catch (IOException e) { err.println("Error: Cannot read or write configuration. Check path and permissions."); return 2; }
        catch (IllegalArgumentException e) { err.println("Error: " + e.getMessage()); return 2; }
    }
    private int monitor(String[] args, PrintStream out) throws IOException {
        if (args.length < 2) throw new IllegalArgumentException("Usage: apiwatch monitor list|add|remove");
        switch (args[1]) {
            case "list" -> {
                var o = options(args,2,Set.of("--config","--env"));
                var c = ConfigStore.load(file(o),o.get("--env"));
                out.printf("Project: %s | Environment: %s%n",c.project(),c.environment());
                for (var m : c.monitors()) out.printf("%-20s %-4s %6ds %s%n",m.name(),m.request().method(),m.intervalSeconds(),m.enabled()?"enabled":"disabled");
                out.printf("%d monitors%n",c.monitors().size());
            }
            case "add" -> {
                if (args.length < 3) throw new IllegalArgumentException("Usage: apiwatch monitor add <name> --url <url> [--interval 60s]");
                var o = options(args,3,Set.of("--config","--url","--path","--interval"));
                ConfigStore.add(file(o),args[2],o.get("--url"),o.get("--path"),ConfigStore.quantity(o.getOrDefault("--interval","60s"),"s",1,86400));
                out.println("Monitor saved.");
            }
            case "remove" -> {
                if (args.length < 3) throw new IllegalArgumentException("Usage: apiwatch monitor remove <name>");
                var o = options(args,3,Set.of("--config")); ConfigStore.remove(file(o),args[2]); out.println("Monitor removed.");
            }
            default -> throw new IllegalArgumentException("Unknown monitor subcommand.");
        }
        return 0;
    }
    static List<ProjectConfig.SavedMonitor> select(ProjectConfig config,String name) {
        var selected = config.monitors().stream().filter(ProjectConfig.SavedMonitor::enabled).filter(m -> name == null || m.name().equals(name)).toList();
        if (selected.isEmpty()) throw new IllegalArgumentException("No enabled monitors match the selection."); return selected;
    }
    static Path file(Map<String,String> options) { return Path.of(options.getOrDefault("--config","apiwatch.yml")); }
    static Map<String,String> options(String[] args,int start,Set<String> allowed) {
        var options = new LinkedHashMap<String,String>();
        for (int i=start;i<args.length;i+=2) {
            if (!allowed.contains(args[i]) || i+1>=args.length || args[i+1].startsWith("--") || options.putIfAbsent(args[i],args[i+1])!=null)
                throw new IllegalArgumentException("Unknown, duplicate or missing option. Use --help.");
        }
        return options;
    }
    static void printResult(ProjectConfig.SavedMonitor m, MonitorResult r, PrintStream out) {
        out.printf("%s | %-20s | %-17s | HTTP %s | %d ms%n",r.checkedAt(),m.name(),r.outcome(),r.statusCode()==null?"N/A":r.statusCode(),r.elapsedMillis());
        for (var a:r.assertions()) if (!a.passed()) out.printf("  [FAIL] %s: %s%n",a.rule(),a.detail());
        if (!r.passed() && r.assertions().isEmpty()) out.println("  " + r.detail());
    }
    static void help(PrintStream out) {
        out.println("""
                Project commands (default --config apiwatch.yml):
                  init [--config file]
                  validate [--env name] [--config file]
                  monitor list [--env name] [--config file]
                  monitor add <name> (--url URL | --path /path) [--interval 60s] [--config file]
                  monitor remove <name> [--config file]
                  history [--env name] [--monitor name] [--last 24h] [--limit 20] [--config file]
                  status [--env name] [--monitor name] [--config file]
                  report [--env name] [--monitor name] [--last 24h] [--format text|json|csv|html] [--config file]
                  notify pending|flush [--env name] [--limit 20] [--config file]
                  run [--env name] [--monitor name] [--config file]
                  start [--env name] [--monitor name] [--workers 4] [--cycles N] [--interval 5s] [--ui auto|dashboard|plain] [--config file]
                  doctor [--env name] [--config file]
                  prune [--keep-days 30] [--confirm true] [--env name] [--config file]
                """);
        IncidentCommands.help(out);
        IntegrationCommands.help(out);
    }
}
