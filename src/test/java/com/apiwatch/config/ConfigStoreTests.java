package com.apiwatch.config;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
class ConfigStoreTests {
    @TempDir Path temp;
    @Test void initAndLoad() throws Exception {
        Path file=temp.resolve("apiwatch.yml"); ConfigStore.init(file);
        var c=ConfigStore.load(file,null);
        assertEquals("demo-api",c.project()); assertEquals("local",c.environment());
        assertEquals(2,c.monitors().size()); assertEquals(5,c.monitors().getFirst().intervalSeconds());
        assertEquals("http://127.0.0.1:8765/health",c.monitors().getFirst().request().target().toString());
        assertEquals(3,c.monitors().getFirst().request().rules().size());
        assertThrows(FileAlreadyExistsException.class,()->ConfigStore.init(file));
    }
    @Test void addRemoveAndRejectDuplicates() throws Exception {
        Path file=temp.resolve("apiwatch.yml"); ConfigStore.init(file);
        ConfigStore.add(file,"extra",null,"/extra",12);
        assertEquals(3,ConfigStore.load(file,null).monitors().size());
        assertThrows(IllegalArgumentException.class,()->ConfigStore.add(file,"extra",null,"/extra",12));
        ConfigStore.remove(file,"extra"); assertEquals(2,ConfigStore.load(file,null).monitors().size());
    }
    @Test void environmentOverride() throws Exception {
        Path file=temp.resolve("apiwatch.yml"); Files.writeString(file,ConfigStore.TEMPLATE.replace("monitors:","  staging:\n    base-url: https://example.com\nmonitors:"));
        assertEquals("https://example.com/health",ConfigStore.load(file,"staging").monitors().getFirst().request().target().toString());
        assertThrows(IllegalArgumentException.class,()->ConfigStore.load(file,"missing"));
    }
    @Test void rejectsBadConfiguration() throws Exception {
        Path file=temp.resolve("apiwatch.yml");
        for (String text : java.util.List.of(ConfigStore.TEMPLATE.replace("5s","0s"),ConfigStore.TEMPLATE.replace("/health","//bad.example"),ConfigStore.TEMPLATE.replace("method: GET","method: HEAD"),ConfigStore.TEMPLATE+"\nproject: duplicate\n",ConfigStore.TEMPLATE.replace("status: 200","status: 900"),"!!java.net.URL ['https://example.com']")) {
            Files.writeString(file,text); assertThrows(IllegalArgumentException.class,()->ConfigStore.load(file,null));
        }
    }
    @Test void rejectsOversize() throws Exception {
        Path file=temp.resolve("apiwatch.yml"); Files.writeString(file,"x".repeat(ConfigStore.MAX_BYTES+1));
        assertThrows(IllegalArgumentException.class,()->ConfigStore.load(file,null));
    }
}
