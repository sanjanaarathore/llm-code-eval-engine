package com.evalengine.dto;

import com.evalengine.model.CorrectnessStatus;
import com.evalengine.model.ModelResponse;

import java.util.Comparator;
import java.util.List;

public record ModelResponseDto(
        Long id,
        String variantLabel,
        String modelName,
        double temperature,
        String generatedCode,
        boolean compiled,
        boolean executionSucceeded,
        boolean passed,
        CorrectnessStatus correctnessStatus,
        String stdout,
        String errorMessage,
        long compilationTimeMs,
        long executionTimeMs,
        long generationLatencyMs,
        Integer promptTokens,
        Integer completionTokens,
        Integer totalTokens,
        int passedTestCount,
        int totalTestCount,
        boolean demoMode,
        List<TestCaseDto.TestCaseResultView> testResults
) {
    public static ModelResponseDto from(ModelResponse response) {
        var tests = response.getTestResults().stream()
                .map(TestCaseDto.TestCaseResultView::from)
                .sorted(Comparator.comparingInt(TestCaseDto.TestCaseResultView::ordinalIndex))
                .toList();
        return new ModelResponseDto(
                response.getId(),
                response.getVariantLabel(),
                response.getModelName(),
                response.getTemperature(),
                response.getGeneratedCode(),
                response.isCompiled(),
                response.isExecutionSucceeded(),
                response.isPassed(),
                response.getCorrectnessStatus(),
                response.getStdout() == null ? "" : response.getStdout(),
                response.getErrorMessage() == null ? "" : response.getErrorMessage(),
                response.getCompilationTimeMs(),
                response.getExecutionTimeMs(),
                response.getGenerationLatencyMs(),
                response.getPromptTokens(),
                response.getCompletionTokens(),
                response.getTotalTokens(),
                response.getPassedTestCount(),
                response.getTotalTestCount(),
                response.isDemoMode(),
                tests
        );
    }
}
