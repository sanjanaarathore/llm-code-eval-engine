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
            @NotNull @Size(max = 4000) String expectedOutput
    ) {
    }

    public record TestCaseView(Long id, int ordinalIndex, String name, String stdin, String expectedOutput) {
        public static TestCaseView from(EvalTestCase tc) {
            return new TestCaseView(tc.getId(), tc.getOrdinalIndex(), tc.getName(), tc.getStdin(), tc.getExpectedOutput());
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
