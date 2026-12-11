package com.apiwatch.cli;
import com.apiwatch.config.ProjectConfig;
import com.apiwatch.config.ProjectConfig.SavedMonitor;
import com.apiwatch.monitoring.model.*;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class LiveDashboardTests {
    @Test void autoModeRequiresTerminalAndHonorsCiAndNoColor() {
        assertTrue(LiveDashboard.auto(true,Map.of("WT_SESSION","demo")));
        assertFalse(LiveDashboard.auto(false,Map.of("TERM","xterm")));
        assertFalse(LiveDashboard.auto(true,Map.of("TERM","xterm","CI","true")));
        assertFalse(LiveDashboard.auto(true,Map.of("TERM","xterm","NO_COLOR","")));
        assertFalse(LiveDashboard.enabled("plain",System.out));
        assertThrows(IllegalArgumentException.class,()->LiveDashboard.enabled("invalid",System.out));
    }
    @Test void frameTracksResultsAndRestoresScreen() {
        var monitor=new SavedMonitor("health",new MonitorRequest(URI.create("https://example.com"),Duration.ofSeconds(1),200),1,true);
        var config=new ProjectConfig("demo","local",List.of(monitor));
        var bytes=new ByteArrayOutputStream();
        try(var out=new PrintStream(bytes,true,StandardCharsets.UTF_8);var ui=new LiveDashboard(config,List.of(monitor),1,out,false)) {
            ui.update(monitor,new MonitorResult(monitor.request(),Instant.now(),503,12,MonitorResult.Outcome.STATUS_MISMATCH,"test",List.of()));
            ui.update(monitor,new MonitorResult(monitor.request(),Instant.now(),200,3,MonitorResult.Outcome.PASSED,"test",List.of()));
            ui.events().println("INCIDENT RESOLVED | ID 1 | health");
            String frame=ui.frame();assertTrue(frame.contains("PASSED"));assertTrue(frame.contains("1 passed | 1 failed"));assertTrue(frame.contains("INCIDENT RESOLVED"));assertTrue(frame.contains("......-+"));
        }
        String output=bytes.toString(StandardCharsets.UTF_8);assertTrue(output.contains("\u001b[?1049h"));assertTrue(output.endsWith("\u001b[0m\u001b[?25h\u001b[?1049l"));
    }
}
