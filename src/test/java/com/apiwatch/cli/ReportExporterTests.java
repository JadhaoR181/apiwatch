package com.apiwatch.cli;
import com.apiwatch.history.HistoryStore;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.time.Instant;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
class ReportExporterTests {
    @Test void jsonIsMachineReadable() {
        var bytes=new ByteArrayOutputStream();ReportExporter.print(new HistoryStore.Scope("demo","local"),null,Instant.EPOCH,new HistoryStore.Stats(4,3,4,15.0,20L),"json",new PrintStream(bytes));
        var node=JsonMapper.builder().build().readTree(bytes.toByteArray());assertEquals("75.0",node.get("successRate").asText());assertEquals("4",node.get("checks").asText());
    }
    @Test void escapesCsvAndHtml(){assertEquals("\"'=1+1\"",ReportExporter.csv("=1+1"));assertEquals("&lt;script&gt;",ReportExporter.html("<script>"));}
}
