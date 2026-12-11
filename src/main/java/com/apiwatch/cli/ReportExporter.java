package com.apiwatch.cli;
import com.apiwatch.history.HistoryStore;
import java.io.PrintStream;
import java.time.Instant;
import java.util.*;
import tools.jackson.databind.json.JsonMapper;

final class ReportExporter {
    static void print(HistoryStore.Scope scope,String monitor,Instant since,HistoryStore.Stats s,String format,PrintStream out) {
        var row=new LinkedHashMap<String,Object>();
        row.put("project",scope.project());row.put("environment",scope.environment());row.put("monitor",monitor);row.put("since",since.toString());
        row.put("checks",s.total());row.put("passed",s.passed());row.put("failed",s.total()-s.passed());row.put("successRate",s.total()==0?null:s.successRate());row.put("httpSamples",s.httpSamples());row.put("averageMillis",s.averageMillis());row.put("p95Millis",s.p95Millis());
        switch(format) {
            case "json" -> out.println(JsonMapper.builder().build().writeValueAsString(row));
            case "csv" -> {out.println(String.join(",",row.keySet()));out.println(row.values().stream().map(ReportExporter::csv).collect(java.util.stream.Collectors.joining(",")));}
            case "html" -> {out.println("<!doctype html><html lang=\"en\"><meta charset=\"utf-8\"><title>APIWatch reliability report</title><style>body{font:16px system-ui;max-width:800px;margin:40px auto;padding:16px;color:#172033}table{border-collapse:collapse;width:100%}th,td{text-align:left;padding:10px;border-bottom:1px solid #ddd}th{width:40%}</style><h1>APIWatch reliability report</h1><p>Check success rate is based on recorded checks, not time-based availability.</p><table>");row.forEach((k,v)->out.printf("<tr><th>%s</th><td>%s</td></tr>%n",html(k),html(v==null?"N/A":v.toString())));out.println("</table></html>");}
            default -> throw new IllegalArgumentException("Use --format text, json, csv or html.");
        }
    }
    static String csv(Object value){if(value==null)return "";String s=value.toString();if(s.matches("(?s)^\\s*[=+@\\-].*") || s.startsWith("\t") || s.startsWith("\r") || s.startsWith("\n"))s="'"+s;return "\""+s.replace("\"","\"\"")+"\"";}
    static String html(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;");}
}
