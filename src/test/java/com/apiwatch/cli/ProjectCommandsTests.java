package com.apiwatch.cli;
import com.apiwatch.config.ConfigStore;
import com.apiwatch.monitoring.model.*;
import com.apiwatch.monitoring.service.MonitoringService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.io.*;
import java.time.Instant;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class ProjectCommandsTests {
    @TempDir Path temp;
    @Test void validateAndListDoNotCallNetwork() throws Exception {
        var service=mock(MonitoringService.class); var cli=new ApiWatchCli(service); var file=temp.resolve("config.yml");
        try(var out=new PrintStream(OutputStream.nullOutputStream())) {
            assertEquals(0,cli.execute(new String[]{"init","--config",file.toString()},out,out));
            assertEquals(0,cli.execute(new String[]{"validate","--config",file.toString()},out,out));
            assertEquals(0,cli.execute(new String[]{"monitor","list","--config",file.toString()},out,out));
            assertEquals(2,cli.execute(new String[]{"init","--config",file.toString()},out,out));
        }
        verifyNoInteractions(service);
    }
    @Test void runUsesSavedChecksAndExitCode() throws Exception {
        var service=mock(MonitoringService.class); var cli=new ApiWatchCli(service); var file=temp.resolve("config.yml"); ConfigStore.init(file);
        when(service.check(any(MonitorRequest.class))).thenAnswer(i -> new MonitorResult(i.getArgument(0),Instant.now(),503,10,MonitorResult.Outcome.STATUS_MISMATCH,"test",List.of()));
        try(var out=new PrintStream(OutputStream.nullOutputStream())) { assertEquals(1,cli.execute(new String[]{"run","--config",file.toString()},out,out)); }
        var bytes=new ByteArrayOutputStream();
        try(var out=new PrintStream(bytes)) {
            assertEquals(0,cli.execute(new String[]{"history","--config",file.toString()},out,out));
            assertEquals(0,cli.execute(new String[]{"report","--config",file.toString()},out,out));
        }
        assertTrue(bytes.toString().contains("Checks: 2 | Passed: 0 | Failed: 2"));
        verify(service,times(2)).check(any(MonitorRequest.class));
    }
}
