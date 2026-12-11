package com.apiwatch.cli;

import com.apiwatch.config.ProjectConfig;
import com.apiwatch.config.ProjectConfig.SavedMonitor;
import com.apiwatch.monitoring.model.MonitorResult;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/** Single renderer; worker threads publish immutable result snapshots, not terminal escape codes. */
final class LiveDashboard implements AutoCloseable {
    private static final String ESC="\u001b[", ENTER=ESC+"?1049h"+ESC+"?25l"+ESC+"2J", LEAVE=ESC+"0m"+ESC+"?25h"+ESC+"?1049l";
    private static final int PAGE_SIZE=7, WIDTH=75;
    private final PrintStream out, eventStream;
    private final ProjectConfig config;
    private final List<SavedMonitor> monitors;
    private final int workers;
    private final Map<String,Row> latest=new HashMap<>();
    private final Map<String,String> trend=new HashMap<>();
    private final ArrayDeque<String> recent=new ArrayDeque<>();
    private final ScheduledExecutorService renderer;
    private final Thread shutdown;
    private final long began=System.nanoTime();
    private final boolean color;
    private long passed,failed,interrupted,frames;
    private boolean closed;
    private record Row(String outcome,Integer http,long millis) { }

    static boolean enabled(String mode,PrintStream out) {
        return switch(mode) {
            case "plain" -> false;
            case "dashboard" -> true;
            case "auto" -> out==System.out && auto(System.console()!=null, System.getenv());
            default -> throw new IllegalArgumentException("Use --ui auto, dashboard or plain.");
        };
    }
    static boolean auto(boolean console,Map<String,String> env) {
        if(!console || env.containsKey("CI") || env.containsKey("NO_COLOR") || "dumb".equals(env.get("TERM"))) return false;
        return env.containsKey("WT_SESSION") || env.containsKey("ANSICON") || "vscode".equals(env.get("TERM_PROGRAM")) ||
                (env.get("TERM")!=null && !env.get("TERM").isBlank());
    }
    LiveDashboard(ProjectConfig config,List<SavedMonitor> monitors,int workers,PrintStream out) {
        this(config,monitors,workers,out,!System.getenv().containsKey("NO_COLOR"));
    }
    LiveDashboard(ProjectConfig config,List<SavedMonitor> monitors,int workers,PrintStream out,boolean color) {
        this.config=config;this.monitors=List.copyOf(monitors);this.workers=workers;this.out=out;this.color=color;
        eventStream=new PrintStream(new OutputStream(){
            private final ByteArrayOutputStream buffer=new ByteArrayOutputStream();
            @Override public synchronized void write(int b){
                if(b=='\n'){addEvent(buffer.toString(StandardCharsets.UTF_8).stripTrailing());buffer.reset();}
                else if(buffer.size()<512)buffer.write(b);
            }
        },true,StandardCharsets.UTF_8);
        renderer=Executors.newSingleThreadScheduledExecutor(r->{var t=new Thread(r,"apiwatch-dashboard");t.setDaemon(true);return t;});
        shutdown=new Thread(this::close,"apiwatch-terminal-restore");
        Runtime.getRuntime().addShutdownHook(shutdown);
        out.print(ENTER);out.flush();
        render();renderer.scheduleAtFixedRate(this::render,0,250,TimeUnit.MILLISECONDS);
    }
    PrintStream events(){return eventStream;}
    synchronized void update(SavedMonitor monitor,MonitorResult result) {
        if(closed)return;
        if(result.outcome()==MonitorResult.Outcome.INTERRUPTED){interrupted++;return;}
        latest.put(monitor.name(),new Row(result.outcome().name(),result.statusCode(),result.elapsedMillis()));
        remember(monitor.name(),result.passed());
        if(result.passed())passed++;else {failed++;addEvent(monitor.name()+" | "+result.outcome());}
    }
    synchronized void failure(SavedMonitor monitor){if(closed)return;latest.put(monitor.name(),new Row("INTERNAL_ERROR",null,0));failed++;remember(monitor.name(),false);addEvent(monitor.name()+" | INTERNAL_ERROR");}
    private void remember(String name,boolean ok){String s=trend.getOrDefault(name,"")+(ok?"+":"-");trend.put(name,s.substring(Math.max(0,s.length()-8)));}
    private synchronized void addEvent(String event){if(closed || event.isBlank())return;recent.addLast(clean(event,WIDTH));while(recent.size()>3)recent.removeFirst();}
    private static String clean(String value,int width) {
        // Keep the frame ASCII and remove controls, escape sequences and bidi characters.
        String s=value.replaceAll("[^ -~]","?");return s.length()>width?s.substring(0,width-3)+"...":s;
    }
    private String paint(String code,String s){return color?ESC+code+"m"+s+ESC+"0m":s;}
    private String rule(){return "-".repeat(WIDTH);}
    synchronized String frame() {
        int pages=Math.max(1,(monitors.size()+PAGE_SIZE-1)/PAGE_SIZE);
        int page=(int)((frames/20)%pages);
        char spin="|/-\\".charAt((int)(frames%4));frames++;
        long seconds=Duration.ofNanos(System.nanoTime()-began).toSeconds();
        long up=latest.values().stream().filter(r->r.outcome().equals("PASSED")).count();
        long down=latest.size()-up;
        StringBuilder b=new StringBuilder();
        b.append(paint("1;36"," APIWATCH  v"+ApiWatchVersion.VALUE+"  "+spin+" LIVE")).append('\n');
        b.append(' ').append(clean(config.project()+" / "+config.environment(),WIDTH-1)).append('\n');
        b.append(" ").append(clean("Elapsed "+seconds+"s | Workers "+Math.min(workers,monitors.size())+" | Checks "+(passed+failed),WIDTH-1)).append('\n');
        b.append(' ').append(paint("32","UP "+up)).append("   ").append(paint("31","FAILED "+down)).append("   WAITING ").append(monitors.size()-latest.size()).append('\n');
        b.append(rule()).append('\n');
        b.append(String.format(Locale.ROOT," %-22s %-19s %5s %10s %8s%n","MONITOR","LAST CHECK","HTTP","LATENCY","RECENT"));
        for(int i=page*PAGE_SIZE;i<Math.min(monitors.size(),(page+1)*PAGE_SIZE);i++) {
            var m=monitors.get(i);var r=latest.get(m.name());String state=r==null?"WAITING":r.outcome();
            b.append(String.format(Locale.ROOT," %-22s ",clean(m.name(),22)));
            b.append(paint(r==null?"33":state.equals("PASSED")?"32":"31",String.format(Locale.ROOT,"%-19s",state)));
            b.append(String.format(Locale.ROOT," %5s %10s ",r==null||r.http()==null?"-":r.http(),r==null?"-":r.millis()+" ms"));
            String history=trend.getOrDefault(m.name(),"");b.append(".".repeat(8-history.length()));
            for(char value:history.toCharArray())b.append(paint(value=='+'?"32":"31",String.valueOf(value)));b.append('\n');
        }
        b.append(rule()).append('\n');
        b.append(" Session: ").append(passed).append(" passed | ").append(failed).append(" failed | ").append(interrupted).append(" interrupted\n");
        b.append(" Page ").append(page+1).append('/').append(pages).append(" | Latest events\n");
        for(var event:recent)b.append(" ").append(clean(event,WIDTH-1)).append('\n');
        if(recent.isEmpty())b.append(" No failure or incident events yet.\n");
        b.append(rule()).append('\n').append(" Ctrl+C to stop | SQLite history persists");return b.toString();
    }
    private synchronized void render(){
        if(closed)return;
        String text=frame().replace("\r\n","\n");
        // Clear each line before redrawing; otherwise shorter text leaves old characters.
        out.print(ESC+"H"+ESC+"2K"+text.replace("\n","\r\n"+ESC+"2K")+ESC+"J");out.flush();
    }
    @Override public synchronized void close(){
        if(closed)return;closed=true;renderer.shutdownNow();out.print(LEAVE);out.flush();
        try {Runtime.getRuntime().removeShutdownHook(shutdown);}catch(IllegalStateException ignored){}
    }
}
