package com.apiwatch.monitoring.validation;
/** Rule identifiers and diagnostic messages never include actual payload or header values. */
public record AssertionResult(String rule, boolean passed, String detail) { }
