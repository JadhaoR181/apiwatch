package com.apiwatch.integration;
import com.apiwatch.monitoring.model.TargetUrl;
import tools.jackson.databind.JsonNode;
import java.util.*;

/** Conservative local OpenAPI 3 JSON importer. Generates only reviewable, disabled static GET monitors. */
public final class OpenApiImport {
    public record Draft(Map<String,Object> config,int skipped) { }
    public static Draft generate(byte[] document,String project,String baseUrl) {
        JsonNode root=JsonShape.parse(document);
        if(root==null || !root.isObject() || root.get("openapi")==null || !root.get("openapi").asText().startsWith("3."))throw new IllegalArgumentException("Expected OpenAPI 3 JSON.");
        var paths=root.get("paths");if(paths==null || !paths.isObject())throw new IllegalArgumentException("OpenAPI paths missing.");
        var base=TargetUrl.parse(baseUrl);
        var monitors=new ArrayList<Map<String,Object>>();int skipped=0;
        for(var entry:new TreeMap<>(toMap(paths)).entrySet()) {
            String path=entry.getKey();var item=entry.getValue();var get=item.get("get");
            if(!item.isObject() || get==null || !get.isObject() || item.get("$ref")!=null || get.get("$ref")!=null || path.contains("{") || path.contains("}") || path.contains("?") || path.contains("#") || !path.startsWith("/") || path.startsWith("//") || path.contains("\\") || unsafeParams(item.get("parameters")) || unsafeParams(get.get("parameters")) || get.get("requestBody")!=null || secured(get.get("security")!=null?get.get("security"):root.get("security"))) {skipped++;continue;}
            if(monitors.size()>=100){skipped++;continue;}
            try{TargetUrl.parse(base.getScheme()+"://"+base.getRawAuthority()+path);}catch(IllegalArgumentException e){skipped++;continue;}
            var m=new LinkedHashMap<String,Object>();m.put("name","get-"+(monitors.size()+1));m.put("path",path);m.put("method","GET");m.put("enabled",false);m.put("interval","60s");m.put("expect",Map.of("status",200));monitors.add(m);
        }
        if(monitors.isEmpty())throw new IllegalArgumentException("No supported static, unauthenticated GET operations found.");
        var config=new LinkedHashMap<String,Object>();config.put("project",project);config.put("default-environment","local");config.put("environments",Map.of("local",Map.of("base-url",baseUrl)));config.put("monitors",monitors);
        return new Draft(config,skipped);
    }
    private static Map<String,JsonNode> toMap(JsonNode n){var m=new HashMap<String,JsonNode>();for(var e:n.properties())m.put(e.getKey(),e.getValue());return m;}
    private static boolean secured(JsonNode n){return n!=null && (!n.isArray() || n.size()!=0);}
    private static boolean unsafeParams(JsonNode n){
        if(n==null)return false;if(!n.isArray())return true;
        for(int i=0;i<n.size();i++){var p=n.get(i);if(!p.isObject() || p.get("$ref")!=null || p.get("required")!=null && p.get("required").asText().equals("true"))return true;}return false;
    }
}
