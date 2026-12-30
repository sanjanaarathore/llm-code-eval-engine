package com.evalengine.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateEvalRequest(
        @NotBlank @Size(max = 10000, message = "must not exceed 10000 characters")
        String prompt,
        @NotBlank @Size(max = 64)
        @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]{0,63}$", message = "must be a simple ASCII Java class name")
        String className,
        @Size(max = 64)
        String problemId,
        @Size(max = 120)
        String modelA,
        @Size(max = 120)
        String modelB,
        @DecimalMin("0.0") @DecimalMax("2.0")
        Double temperatureA,
        @DecimalMin("0.0") @DecimalMax("2.0")
        Double temperatureB,
        @Valid @Size(max = 25, message = "maximum 25 test cases allowed")
        List<TestCaseDto.TestCaseInput> testCases,
        @Size(max = 24)
        String language,
        @Size(max = 24)
        String comparisonMode,
        Boolean blindReviewEnabled,
        Boolean aiReviewEnabled,
        Boolean repairEnabled,
        @Size(max = 120)
        String problemFamily
) {
    public CreateEvalRequest(String prompt, String className) {
        this(prompt, className, null, null, null, null, null, List.of(), "java", null, false, false, false, null);
    }

    public CreateEvalRequest(String prompt, String className, String problemId,
                             String modelA, String modelB,
                             Double temperatureA, Double temperatureB,
                             List<TestCaseDto.TestCaseInput> testCases) {
        this(prompt, className, problemId, modelA, modelB, temperatureA, temperatureB, testCases,
                "java", null, false, false, false, null);
    }
}
