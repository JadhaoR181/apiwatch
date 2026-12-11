package com.apiwatch.integration;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Hash only the structure, not scalar values. Arrays compare the set of distinct element shapes. */
public final class JsonShape {
    private static final JsonMapper MAPPER=JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY).build();
    public static JsonNode parse(byte[] bytes) {return MAPPER.readTree(bytes);}
    public static String fingerprint(byte[] bytes) {
        var node=parse(bytes);if(node==null || node.isMissingNode())throw new IllegalArgumentException("Expected a JSON document.");
        return "shape-v1:"+shape(node,0);
    }
    private static String shape(JsonNode node,int depth) {
        if(depth>64)throw new IllegalArgumentException("JSON structure exceeds depth limit.");
        var canonical=new StringBuilder();
        if(node.isObject()) {
            canonical.append("object:");
            var fields=new TreeMap<String,JsonNode>();for(var e:node.properties())fields.put(e.getKey(),e.getValue());
            fields.forEach((k,v)->canonical.append(k.length()).append(':').append(k).append(':').append(shape(v,depth+1)).append(';'));
        }else if(node.isArray()) {
            canonical.append("array:");var items=new TreeSet<String>();for(int i=0;i<node.size();i++)items.add(shape(node.get(i),depth+1));items.forEach(canonical::append);
        }else canonical.append(node.isIntegralNumber()?"INTEGER":node.getNodeType().name());
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
}
