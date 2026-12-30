package com.evalengine.dto;

import com.evalengine.model.CorrectnessStatus;
import com.evalengine.model.EvalTestCase;
import com.evalengine.model.TestCaseResult;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class TestCaseDto {

    private TestCaseDto() {
    }

    public record TestCaseInput(
            @Size(max = 120) String name,
            @Size(max = 4000) String stdin,
            @NotNull @Size(max = 4000) String expectedOutput,
            @Size(max = 48) String category,
            @Size(max = 16) String visibility,
            @Size(max = 32) String source,
            Boolean verified,
            @Size(max = 24) String comparisonMode,
            Double numericTolerance
    ) {
        public TestCaseInput(String name, String stdin, String expectedOutput) {
            this(name, stdin, expectedOutput, "standard", "VISIBLE", "USER", true, "NORMALIZED", null);
        }
    }

    public record TestCaseView(
            Long id,
            int ordinalIndex,
            String name,
            String stdin,
            String expectedOutput,
            String category,
            String visibility,
            String source,
            boolean verified,
            String comparisonMode,
            Double numericTolerance
    ) {
        public static TestCaseView from(EvalTestCase tc, boolean redactHidden) {
            boolean isPrivate = "HIDDEN".equalsIgnoreCase(tc.getVisibility()) || "HOLDOUT".equalsIgnoreCase(tc.getVisibility());
            boolean redact = redactHidden && isPrivate;
            return new TestCaseView(
                    tc.getId(),
                    tc.getOrdinalIndex(),
                    tc.getName(),
                    redact ? "[REDACTED]" : tc.getStdin(),
                    redact ? "[REDACTED]" : tc.getExpectedOutput(),
                    tc.getCategory(),
                    tc.getVisibility(),
                    tc.getSource(),
                    tc.isVerified(),
                    tc.getComparisonMode(),
                    tc.getNumericTolerance()
            );
        }

        public static TestCaseView from(EvalTestCase tc) {
            return from(tc, true);
        }
    }

    public record TestCaseResultView(
            Long id,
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
        public static TestCaseResultView from(TestCaseResult result) {
            return new TestCaseResultView(
                    result.getId(),
                    result.getOrdinalIndex(),
                    result.getName(),
                    result.getStdin(),
                    result.getExpectedOutput(),
                    result.getActualOutput() == null ? "" : result.getActualOutput(),
                    result.isPassed(),
                    result.getStatus(),
                    result.getErrorMessage() == null ? "" : result.getErrorMessage(),
                    result.getExecutionTimeMs()
            );
        }
    }
}
