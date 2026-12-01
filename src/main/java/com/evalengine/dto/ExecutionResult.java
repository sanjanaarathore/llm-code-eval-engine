package com.evalengine.dto;

public record ExecutionResult(
        boolean compiled,
        boolean passed,
        String stdout,
        String errorMessage,
        long executionTimeMs
) {
}
