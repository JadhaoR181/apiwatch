package com.apiwatch.cli;
import com.apiwatch.config.*;
import com.apiwatch.history.HistoryStore;
import com.apiwatch.integration.*;
import com.apiwatch.monitoring.client.HttpMonitorClient;
import com.apiwatch.monitoring.model.*;
import com.apiwatch.monitoring.service.MonitoringService;
import java.io.*;
import java.nio.file.*;
import java.sql.SQLException;
import java.util.*;
import tools.jackson.core.JacksonException;

final class IntegrationCommands {
    static int execute(String[] args,MonitoringService service,PrintStream out,PrintStream err) throws IOException,SQLException {
        return switch(args[0]) {
            case "import" -> importOpenApi(args,out);
            case "compare" -> compare(args,service,out);
            case "drift" -> drift(args,out,err);
            default -> throw new IllegalArgumentException("Unknown integration command.");
        };
    }
    private static String required(Map<String,String> o,String key){String s=o.get(key);if(s==null || s.isBlank())throw new IllegalArgumentException(key+" is required.");return s;}
    private static int importOpenApi(String[] args,PrintStream out) throws IOException {
        if(args.length<3 || !args[1].equals("openapi"))throw new IllegalArgumentException("Usage: import openapi <file> --base-url URL --project name --config new.yml");
        var o=ProjectCommands.options(args,3,Set.of("--config","--base-url","--project"));
        byte[] bytes;try(var in=Files.newInputStream(Path.of(args[2]))){bytes=in.readNBytes(1024*1024+1);}if(bytes.length>1024*1024)throw new IllegalArgumentException("OpenAPI document exceeds 1 MiB.");
        try {
            var draft=OpenApiImport.generate(bytes,required(o,"--project"),required(o,"--base-url"));
            ConfigStore.createImported(Path.of(required(o,"--config")),draft.config());
            out.printf("Created %d disabled GET monitor(s); skipped %d path(s). Review paths, expectations and enable selected monitors before running.%n",((List<?>)draft.config().get("monitors")).size(),draft.skipped());return 0;
        }catch(JacksonException e){throw new IllegalArgumentException("Invalid OpenAPI JSON.");}
    }
    private static int compare(String[] args,MonitoringService service,PrintStream out) throws IOException {
        var o=ProjectCommands.options(args,1,Set.of("--config","--monitor","--from","--to"));
        String name=required(o,"--monitor"),from=required(o,"--from"),to=required(o,"--to");if(from.equals(to))throw new IllegalArgumentException("Choose two different environments.");
        var a=ConfigStore.load(ProjectCommands.file(o),from);var b=ConfigStore.load(ProjectCommands.file(o),to);
        var am=ProjectCommands.select(a,name).getFirst();var bm=ProjectCommands.select(b,name).getFirst();
        BearerCredentials.resolve(am.request()); BearerCredentials.resolve(bm.request());
        var ar=service.check(am.request());out.println("Environment: "+from);ProjectCommands.printResult(am,ar,out);if(ar.outcome()==MonitorResult.Outcome.INTERRUPTED)return 3;
        var br=service.check(bm.request());out.println("Environment: "+to);ProjectCommands.printResult(bm,br,out);if(br.outcome()==MonitorResult.Outcome.INTERRUPTED)return 3;
        if(ar.statusCode()!=null && br.statusCode()!=null)out.printf("Latency delta (%s minus %s): %d ms%n",to,from,br.elapsedMillis()-ar.elapsedMillis());
        return ar.passed()&&br.passed()?0:1;
    }
    private static int drift(String[] args,PrintStream out,PrintStream err) throws IOException,SQLException {
        if(args.length<2 || !Set.of("capture","check").contains(args[1]))throw new IllegalArgumentException("Usage: drift capture|check --monitor name [--config file]");
        boolean capture=args[1].equals("capture");var o=ProjectCommands.options(args,2,capture?Set.of("--config","--env","--monitor","--replace"):Set.of("--config","--env","--monitor"));
        if(o.containsKey("--replace") && !o.get("--replace").equals("true"))throw new IllegalArgumentException("Use --replace true to replace an existing baseline.");
        var f=ProjectCommands.file(o);var c=ConfigStore.load(f,o.get("--env"));var m=ProjectCommands.select(c,required(o,"--monitor")).getFirst();
        BearerCredentials.resolve(m.request());
        if(m.request().method()!=MonitorRequest.Method.GET)throw new IllegalArgumentException("Drift requires a GET monitor.");
        var scope=new HistoryStore.Scope(c.project(),c.environment());
        try(var store=new HistoryStore(HistoryStore.databaseFor(f));var client=new HttpMonitorClient()) {
            String old=store.baseline(scope,m.name());boolean replace=o.containsKey("--replace");
            if(capture && old!=null&&!replace)throw new IllegalArgumentException("Baseline exists; use --replace true after reviewing the change.");
            if(!capture && old==null)throw new IllegalArgumentException("No baseline. Run drift capture first.");
            String shape;
            try {
                var response=client.execute(m.request());
                if(response.statusCode()!=m.request().expectedStatus()) {err.println("Drift unavailable: unexpected HTTP status.");return 1;}
                if(!response.headers().allValues("Content-Encoding").stream().allMatch(v->v.equalsIgnoreCase("identity"))) {err.println("Drift unavailable: unsupported content encoding.");return 1;}
                shape=JsonShape.fingerprint(response.body());
            }catch(JacksonException|IllegalArgumentException|IOException e){err.println("Drift unavailable: HTTP or JSON processing failed.");return 1;}
            catch(InterruptedException e){Thread.currentThread().interrupt();return 3;}
            if(capture){if(!store.captureBaseline(scope,m.name(),shape,replace))throw new IllegalArgumentException("Baseline already exists.");out.println("JSON structure baseline saved.");return 0;}
            boolean same=old.equals(shape);out.println(same?"DRIFT CHECK PASSED: JSON structure unchanged.":"DRIFT DETECTED: JSON structure changed.");return same?0:1;
        }
    }
    static void help(PrintStream out){out.println("  import openapi <file> --base-url URL --project name --config new.yml\n  compare --monitor name --from env --to env [--config file]\n  drift capture|check --monitor name [--env name] [--config file] (capture: --replace true)");}
}
