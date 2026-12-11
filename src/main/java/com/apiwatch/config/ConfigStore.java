package com.apiwatch.config;

import com.apiwatch.monitoring.model.*;
import com.apiwatch.monitoring.validation.ResponseRule;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

/** Loads only ordinary YAML data, validates all environments before any HTTP request. */
public final class ConfigStore {
    public static final int MAX_BYTES = 256 * 1024;
    public static final int MAX_MONITORS = 100;
    public static final String TEMPLATE = """
            project: demo-api
            incidents:
              failure-threshold: 3
              recovery-threshold: 2
            default-environment: local
            environments:
              local:
                base-url: http://127.0.0.1:8765
            monitors:
              - name: health
                path: /health
                method: GET
                interval: 5s
                timeout: 5s
                expect:
                  status: 200
                  max-latency: 2000ms
                  headers:
                    Content-Type: application/json
                  json:
                    status: UP
              - name: service
                path: /ready
                interval: 10s
                expect:
                  status: 200
            """;
    private ConfigStore() { }

    public static void init(Path file) throws IOException {
        Files.writeString(file, TEMPLATE, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
    }
    public static void createImported(Path file,Map<String,Object> root) throws IOException {
        decode(root,null);
        var options=new org.yaml.snakeyaml.DumperOptions();options.setDefaultFlowStyle(org.yaml.snakeyaml.DumperOptions.FlowStyle.BLOCK);
        byte[] bytes=new Yaml(options).dump(root).getBytes(StandardCharsets.UTF_8);
        if(bytes.length>MAX_BYTES)throw invalid("Configuration exceeds 256 KiB.");
        Files.write(file,bytes,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
    }
    public static ProjectConfig load(Path file, String environment) throws IOException {
        return decode(read(file), environment);
    }
    private static Map<String,Object> read(Path file) throws IOException {
        byte[] bytes;
        try (var input = Files.newInputStream(file)) { bytes = input.readNBytes(MAX_BYTES + 1); }
        if (bytes.length > MAX_BYTES) throw invalid("Configuration exceeds 256 KiB.");
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        options.setMaxAliasesForCollections(0);
        options.setNestingDepthLimit(20);
        options.setCodePointLimit(MAX_BYTES);
        try { return map(new Yaml(new SafeConstructor(options)).load(new String(bytes, StandardCharsets.UTF_8)), "configuration"); }
        catch (YAMLException e) { throw invalid("Invalid YAML syntax, duplicate keys or unsupported YAML construct."); }
    }
    private static ProjectConfig decode(Map<String,Object> root, String requested) {
        keys(root, "project", "default-environment", "environments", "monitors", "incidents", "notifications");
        String project = name(root.get("project"), "project");
        var envs = map(root.get("environments"), "environments");
        if (envs.isEmpty() || envs.size() > 20) throw invalid("Configure 1-20 environments.");
        var bases = new LinkedHashMap<String,URI>();
        for (var e : envs.entrySet()) {
            name(e.getKey(), "environment");
            var env = map(e.getValue(), "environment"); keys(env,"base-url");
            URI base = TargetUrl.parse(string(env.get("base-url"), "base-url"));
            if (base.getRawQuery() != null || (base.getRawPath() != null && !base.getRawPath().isEmpty() && !base.getRawPath().equals("/")))
                throw invalid("Environment base-url must be an HTTP(S) origin, without a path or query.");
            bases.put(e.getKey(), base);
        }
        String fallback = name(root.getOrDefault("default-environment", bases.keySet().iterator().next()), "default-environment");
        if (!bases.containsKey(fallback)) throw invalid("Unknown default environment.");
        String selected = requested == null ? fallback : requested;
        if (!bases.containsKey(selected)) throw invalid("Unknown environment.");
        var definitions = list(root.get("monitors"));
        if (definitions.size() > MAX_MONITORS) throw invalid("At most 100 monitors are supported.");
        var seen = new HashSet<String>(); var result = new ArrayList<ProjectConfig.SavedMonitor>();
        for (Object definition : definitions) {
            var m = map(definition,"monitor");
            keys(m,"name","url","path","method","interval","timeout","enabled","expect","bearer-token-env");
            String n = name(m.get("name"),"monitor name");
            if (!seen.add(n)) throw invalid("Duplicate monitor name: " + n);
            try {
                // Validate relative paths for every configured environment.
                String bearer = m.containsKey("bearer-token-env") ? string(m.get("bearer-token-env"), "bearer-token-env") : null;
                for (URI base : bases.values()) BearerCredentials.validate(target(m, base), bearer);
                URI url = target(m,bases.get(selected));
                var method = MonitorRequest.Method.valueOf(string(m.getOrDefault("method","GET"),"method").toUpperCase(Locale.ROOT));
                int interval = quantity(m.getOrDefault("interval","60s"),"s",1,86400);
                int timeout = quantity(m.getOrDefault("timeout","10s"),"s",1,120);
                Object enabled = m.getOrDefault("enabled",true);
                if (!(enabled instanceof Boolean flag)) throw invalid("enabled must be true or false.");
                var expect = map(m.getOrDefault("expect",Map.of()),"expect");
                keys(expect,"status","max-latency","headers","json");
                int status = quantity(expect.getOrDefault("status",200),"",100,599);
                var rules = new ArrayList<ResponseRule>();
                if (expect.containsKey("max-latency")) rules.add(new ResponseRule.Latency(quantity(expect.get("max-latency"),"ms",1,120000)));
                for (var h : map(expect.getOrDefault("headers",Map.of()),"headers").entrySet())
                    rules.add(new ResponseRule.Header(h.getKey(),string(h.getValue(),"header value")));
                for (var j : map(expect.getOrDefault("json",Map.of()),"json").entrySet())
                    rules.add(new ResponseRule.JsonField(j.getKey(),scalar(j.getValue())));
                if (rules.size() > 32) throw invalid("At most 32 additional assertions are supported.");
                result.add(new ProjectConfig.SavedMonitor(n,new MonitorRequest(url,Duration.ofSeconds(timeout),status,rules,method,bearer),interval,flag));
            } catch (IllegalArgumentException e) { throw invalid("Monitor " + n + ": invalid method, URL, duration or assertion. " + safeMessage(e)); }
        }
        var incidentOptions=map(root.getOrDefault("incidents",Map.of()),"incidents");
        keys(incidentOptions,"failure-threshold","recovery-threshold");
        var policy=new com.apiwatch.incident.IncidentPolicy(quantity(incidentOptions.getOrDefault("failure-threshold",3),"",1,100),quantity(incidentOptions.getOrDefault("recovery-threshold",2),"",1,100));
        var notifications=map(root.getOrDefault("notifications",Map.of()),"notifications");
        keys(notifications,"webhook-env");
        String webhookEnv=null;
        if(notifications.containsKey("webhook-env")) {
            webhookEnv=string(notifications.get("webhook-env"),"webhook-env");
            if(!webhookEnv.matches("[A-Za-z_][A-Za-z0-9_]{0,127}")) throw invalid("Invalid webhook environment variable name.");
        }
        return new ProjectConfig(project, selected, result, policy, webhookEnv);
    }
    private static URI target(Map<String,Object> m, URI base) {
        if (m.containsKey("url") == m.containsKey("path")) throw invalid("Specify exactly one of url or path.");
        if (m.containsKey("url")) return TargetUrl.parse(string(m.get("url"),"url"));
        String path = string(m.get("path"),"path");
        if (!path.startsWith("/") || path.startsWith("//") || path.contains("\\")) throw invalid("path must begin with a single slash.");
        return TargetUrl.parse(base.getScheme() + "://" + base.getRawAuthority() + path);
    }
    // Mutation is intended for a single local writer. YAML comments/formatting are not preserved.
    public static void add(Path file, String monitorName, String url, String path, int interval) throws IOException {
        var root = read(file); decode(root,null);
        var monitors = new ArrayList<Object>(list(root.get("monitors")));
        var m = new LinkedHashMap<String,Object>();
        m.put("name",name(monitorName,"monitor name"));
        if ((url == null) == (path == null)) throw invalid("Specify exactly one of --url or --path.");
        m.put(url != null ? "url" : "path",url != null ? url : path);
        m.put("interval",interval + "s"); monitors.add(m); root.put("monitors",monitors);
        decode(root,null); save(file,root);
    }
    public static void remove(Path file, String monitorName) throws IOException {
        var root = read(file); decode(root,null);
        var monitors = new ArrayList<Object>(list(root.get("monitors")));
        if (!monitors.removeIf(m -> monitorName.equals(map(m,"monitor").get("name")))) throw invalid("Unknown monitor name.");
        root.put("monitors",monitors); decode(root,null); save(file,root);
    }
    private static void save(Path file, Map<String,Object> data) throws IOException {
        Path absolute = file.toAbsolutePath();
        if (Files.isSymbolicLink(absolute)) throw invalid("Refusing to replace a symbolic link.");
        var options = new org.yaml.snakeyaml.DumperOptions();
        options.setDefaultFlowStyle(org.yaml.snakeyaml.DumperOptions.FlowStyle.BLOCK);
        byte[] bytes = new Yaml(options).dump(data).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_BYTES) throw invalid("Configuration exceeds 256 KiB.");
        Path temporary = Files.createTempFile(absolute.getParent(),".apiwatch-", ".tmp");
        try {
            Files.write(temporary,bytes);
            Files.move(temporary,absolute,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporary); }
    }
    public static int quantity(Object value, String suffix, int min, int max) {
        String text = value instanceof String s ? s : value instanceof Integer || value instanceof Long ? value.toString() : "";
        if (!suffix.isEmpty() && text.endsWith(suffix)) text = text.substring(0,text.length()-suffix.length());
        try { int n = Integer.parseInt(text); if (n >= min && n <= max) return n; } catch (NumberFormatException ignored) { }
        throw invalid("Expected integer " + min + "-" + max + (suffix.isEmpty()?"":" ("+suffix+")") + ".");
    }
    private static String safeMessage(IllegalArgumentException e) {
        // Only show messages generated by our own validator; third-party errors may echo sensitive input.
        return e instanceof ConfigError ? e.getMessage() : "Check monitor settings.";
    }
    private static String name(Object value,String label) {
        String s = string(value,label); if (!s.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,63}")) throw invalid("Invalid " + label + ". Use 1-64 letters, digits, underscores or hyphens."); return s;
    }
    private static String string(Object value,String label) {
        if (!(value instanceof String s) || s.isBlank() || s.length() > 4096 || s.chars().anyMatch(Character::isISOControl)) throw invalid("Invalid " + label + ". Quote YAML strings when necessary."); return s;
    }
    private static String scalar(Object value) {
        if (value == null) return "null";
        if (value instanceof String s && s.length() <= 4096) return s;
        if (value instanceof Boolean || value instanceof Number) return value.toString();
        throw invalid("JSON expected value must be a scalar.");
    }
    private static Map<String,Object> map(Object value,String label) {
        if (!(value instanceof Map<?,?> source)) throw invalid(label + " must be a mapping.");
        var result = new LinkedHashMap<String,Object>();
        for (var e : source.entrySet()) { if (!(e.getKey() instanceof String k)) throw invalid("Mapping keys must be strings."); result.put(k,e.getValue()); }
        return result;
    }
    private static List<?> list(Object value) { if (!(value instanceof List<?> l)) throw invalid("monitors must be a list."); return l; }
    private static void keys(Map<String,Object> data,String... allowed) { if (!Set.of(allowed).containsAll(data.keySet())) throw invalid("Unknown configuration field."); }
    private static ConfigError invalid(String message) { return new ConfigError(message); }
    private static final class ConfigError extends IllegalArgumentException { ConfigError(String message) { super(message); } }
}
