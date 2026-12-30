package com.evalengine.service.sandbox;

import com.evalengine.dto.ExecutionResult;
import com.evalengine.dto.TestCaseDto;

import java.util.List;

/** Abstraction over isolated Java compilation and test-case execution. */
public interface CodeExecutionClient {

    record HealthStatus(boolean available, String mode, String message) {
    }

    ExecutionResult execute(String sourceCode, String className, List<TestCaseDto.TestCaseInput> testCases);

    HealthStatus checkHealth();
}
