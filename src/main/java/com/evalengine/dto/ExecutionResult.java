package com.evalengine.dto;

import com.evalengine.model.CorrectnessStatus;

import java.util.List;

public record ExecutionResult(
        boolean compiled,
        boolean executionSucceeded,
        boolean passed,
        CorrectnessStatus correctnessStatus,
        String stdout,
        String errorMessage,
        long compilationTimeMs,
        long executionTimeMs,
        List<TestCaseExecution> testResults,
        int passedTestCount,
        int totalTestCount
) {
    public ExecutionResult(boolean compiled, boolean passed, String stdout, String errorMessage, long executionTimeMs) {
        this(
                compiled,
                compiled && passed,
                passed,
                !compiled ? CorrectnessStatus.COMPILATION_ERROR : (passed ? CorrectnessStatus.PASSED : CorrectnessStatus.RUNTIME_ERROR),
                stdout,
                errorMessage,
                0,
                executionTimeMs,
                List.of(),
                0,
                0
        );
    }

    public record TestCaseExecution(
            int ordinalIndex,
            String name,
            String stdin,
            String expectedOutput,
            String actualOutput,
            boolean passed,
            CorrectnessStatus status,
            String errorMessage,
            long executionTimeMs
    ) {
    }
}
