package com.apiwatch.integration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import com.apiwatch.config.ConfigStore;
import static org.junit.jupiter.api.Assertions.*;
class OpenApiImportTests {
    @TempDir Path dir;
    @Test void importsDisabledStaticGetOnly() throws Exception {
        var draft=OpenApiImport.generate("""
            {"openapi":"3.0.3","paths":{"/health":{"get":{}},"/users/{id}":{"get":{}},"/pay":{"post":{}},"/private":{"get":{"security":[{"key":[]}]}},"/search":{"get":{"parameters":[{"name":"q","in":"query","required":true}]}}}}
            """.getBytes(StandardCharsets.UTF_8),"demo","http://127.0.0.1:8765");
        Path file=dir.resolve("imported.yml");ConfigStore.createImported(file,draft.config());var c=ConfigStore.load(file,null);assertEquals(1,c.monitors().size());assertFalse(c.monitors().getFirst().enabled());assertEquals("/health",c.monitors().getFirst().request().target().getPath());assertEquals(4,draft.skipped());assertThrows(FileAlreadyExistsException.class,()->ConfigStore.createImported(file,draft.config()));
    }
    @Test void rejectsUnsupportedDocuments(){assertThrows(IllegalArgumentException.class,()->OpenApiImport.generate("{}".getBytes(StandardCharsets.UTF_8),"demo","https://example.com"));}
}
