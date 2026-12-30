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
        List<TestCaseDto.TestCaseResultView> testResults,
        String providerId,
        String returnedModel,
        String modelDigest,
        String strategyLabel,
        String promptTemplateVersion,
        String requestId,
        String finishReason,
        boolean isDuplicate,
        String candidateStatus,
        String executionState,
        int attemptNumber,
        int repairAttempt
) {
    public static ModelResponseDto from(ModelResponse response) {
        return from(response, false, response.getVariantLabel());
    }

    /** Maps a response, optionally redacting model/strategy/provider metadata for blind review. */
    public static ModelResponseDto from(ModelResponse response, boolean blind, String displayLabel) {
        var tests = response.getTestResults().stream()
                .map(TestCaseDto.TestCaseResultView::from)
                .sorted(Comparator.comparingInt(TestCaseDto.TestCaseResultView::ordinalIndex))
                .toList();
        return new ModelResponseDto(
                response.getId(),
                displayLabel,
                blind ? "Anonymous Candidate" : response.getModelName(),
                blind ? 0.0 : response.getTemperature(),
                response.getGeneratedCode(),
                response.isCompiled(),
                response.isExecutionSucceeded(),
                response.isPassed(),
                response.getCorrectnessStatus(),
                response.getStdout() == null ? "" : response.getStdout(),
                response.getErrorMessage() == null ? "" : response.getErrorMessage(),
                response.getCompilationTimeMs(),
                response.getExecutionTimeMs(),
                blind ? 0L : response.getGenerationLatencyMs(),
                blind ? null : response.getPromptTokens(),
                blind ? null : response.getCompletionTokens(),
                blind ? null : response.getTotalTokens(),
                response.getPassedTestCount(),
                response.getTotalTestCount(),
                response.isDemoMode(),
                tests,
                blind ? "redacted" : response.getProviderId(),
                blind ? "Anonymous Candidate" : response.getReturnedModel(),
                blind ? null : response.getModelDigest(),
                blind ? null : response.getStrategyLabel(),
                blind ? null : response.getPromptTemplateVersion(),
                blind ? null : response.getRequestId(),
                blind ? null : response.getFinishReason(),
                response.isDuplicate(),
                response.getCandidateStatus(),
                response.getExecutionState(),
                response.getAttemptNumber(),
                response.getRepairAttempt()
        );
    }
}
