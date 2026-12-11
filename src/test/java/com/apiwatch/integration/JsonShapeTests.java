package com.apiwatch.integration;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;
class JsonShapeTests {
    static String fp(String s){return JsonShape.fingerprint(s.getBytes(StandardCharsets.UTF_8));}
    @Test void ignoresValuesKeyOrderAndArrayLength(){assertEquals(fp("{\"a\":[1,2],\"b\":true}"),fp("{\"b\":false,\"a\":[3]}"));}
    @Test void detectsAddedRemovedAndTypedFields(){String a=fp("{\"x\":1}");assertNotEquals(a,fp("{\"x\":\"1\"}"));assertNotEquals(a,fp("{}"));assertNotEquals(a,fp("{\"x\":1,\"y\":null}"));assertNotEquals(fp("[1]"),fp("[1,null]"));}
    @Test void rejectsInvalidJson(){assertThrows(RuntimeException.class,()->fp("{oops"));assertThrows(RuntimeException.class,()->fp("{\"a\":1,\"a\":2}"));}
}
