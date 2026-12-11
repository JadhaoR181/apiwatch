package com.apiwatch.history;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;
class DriftStoreTests {
    @TempDir Path temp;
    @Test void baselineIsScopedPersistentAndRequiresExplicitReplacement() throws Exception {
        Path db=temp.resolve("drift.db");var a=new HistoryStore.Scope("demo","local");var b=new HistoryStore.Scope("demo","prod");
        try(var s=new HistoryStore(db)){assertTrue(s.captureBaseline(a,"health","shape-v1:one",false));assertFalse(s.captureBaseline(a,"health","shape-v1:two",false));}
        try(var s=new HistoryStore(db)){assertEquals("shape-v1:one",s.baseline(a,"health"));assertNull(s.baseline(b,"health"));assertTrue(s.captureBaseline(a,"health","shape-v1:two",true));assertEquals("shape-v1:two",s.baseline(a,"health"));}
    }
}
