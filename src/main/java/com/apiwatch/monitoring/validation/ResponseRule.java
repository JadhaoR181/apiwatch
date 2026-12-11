package com.apiwatch.monitoring.validation;

import java.net.http.HttpHeaders;
import java.util.Locale;
import tools.jackson.databind.JsonNode;
import tools.jackson.core.JsonPointer;

/** Each assertion is a strategy with its own evaluation logic. */
public sealed interface ResponseRule permits ResponseRule.Latency, ResponseRule.Header, ResponseRule.JsonField {
    AssertionResult evaluate(long elapsedMillis, HttpHeaders headers, JsonNode json);

    record Latency(long maxMillis) implements ResponseRule {
        public Latency {
            if (maxMillis < 1 || maxMillis > 120_000) throw new IllegalArgumentException("Latency must be 1-120000 ms.");
        }
        public AssertionResult evaluate(long elapsed, HttpHeaders headers, JsonNode json) {
            return new AssertionResult("LATENCY", elapsed <= maxMillis,
                    "Elapsed " + elapsed + " ms; maximum " + maxMillis + " ms.");
        }
    }
    record Header(String name, String expected) implements ResponseRule {
        public Header {
            if (!name.matches("[!#$%&'*+.^_`|~0-9A-Za-z-]+") || expected.isBlank()
                    || expected.chars().anyMatch(Character::isISOControl)) {
                throw new IllegalArgumentException("Invalid header assertion; use Name=value.");
            }
            name = name.toLowerCase(Locale.ROOT);
        }
        public AssertionResult evaluate(long elapsed, HttpHeaders headers, JsonNode json) {
            boolean passed = headers.allValues(name).stream().anyMatch(expected::equals);
            return new AssertionResult("HEADER " + name, passed,
                    passed ? "Expected header value matched." : "Header absent or value differed.");
        }
    }
    record JsonField(String pointer, String expected) implements ResponseRule {
        public JsonField {
            if (!pointer.startsWith("/")) pointer = "/" + pointer.replace("~", "~0").replace("/", "~1");
            // Validate RFC 6901 escapes explicitly.
            if (pointer.matches("(?s).*~(?:[^01]|$).*")) throw new IllegalArgumentException("Invalid JSON pointer escape.");
            JsonPointer.compile(pointer);
        }
        public AssertionResult evaluate(long elapsed, HttpHeaders headers, JsonNode json) {
            if (json == null) return new AssertionResult("JSON", false, "Response is not a supported valid JSON document.");
            JsonNode value = json.at(pointer);
            boolean passed = !value.isMissingNode() && value.isValueNode() && java.util.Objects.equals(value.asText(), expected);
            return new AssertionResult("JSON", passed, passed ? "Expected scalar matched." : "JSON field missing, non-scalar or different.");
        }
    }
}
