package com.evalengine.dto;

import com.evalengine.model.EvalTask;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.ExecutionMode;
import com.evalengine.model.ModelResponse;
import com.evalengine.model.PreferenceReview;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

public record EvalTaskResponse(
        Long id,
        String prompt,
        String className,
        EvalTaskStatus status,
        ExecutionMode executionMode,
        String problemId,
        String modelA,
        String modelB,
        double temperatureA,
        double temperatureB,
        String failureMessage,
        int attemptCount,
        String ownerUsername,
        Instant createdAt,
        Instant updatedAt,
        Instant startedAt,
        Instant completedAt,
        List<TestCaseDto.TestCaseView> testCases,
        List<ModelResponseDto> modelResponses,
        PreferenceReviewResponse review,
        String language,
        String comparisonMode,
        String providerA,
        String providerB,
        boolean blindReviewEnabled,
        boolean blindActive,
        boolean strategyComparisonExcluded,
        boolean duplicateDetected,
        boolean aiReviewEnabled,
        boolean repairEnabled
) {
    public static EvalTaskResponse from(EvalTask task, PreferenceReview review) {
        return from(task, review, true);
    }

    public static EvalTaskResponse from(EvalTask task, PreferenceReview review, boolean redactHiddenTests) {
        boolean blindActive = task.isBlindReviewEnabled() && review == null && task.getStatus() == EvalTaskStatus.EVALUATED;
        List<ModelResponse> ordered = task.getModelResponses().stream()
                .sorted(Comparator.comparing(ModelResponse::getVariantLabel))
                .toList();

        List<ModelResponseDto> responses;
        if (blindActive && ordered.size() == 2 && task.isBlindOrderSwapped()) {
            // Swap visual slots A/B without leaking identity; ReviewService maps votes back using task.isBlindOrderSwapped().
            responses = List.of(
                    ModelResponseDto.from(ordered.get(1), true, "A"),
                    ModelResponseDto.from(ordered.get(0), true, "B")
            );
        } else {
            responses = ordered.stream()
                    .map(r -> ModelResponseDto.from(r, blindActive, r.getVariantLabel()))
                    .toList();
        }

        var tests = task.getTestCases().stream()
                .map(tc -> TestCaseDto.TestCaseView.from(tc, redactHiddenTests))
                .sorted(Comparator.comparingInt(TestCaseDto.TestCaseView::ordinalIndex))
                .toList();

        return new EvalTaskResponse(
                task.getId(),
                task.getPrompt(),
                task.getClassName(),
                task.getStatus(),
                task.getExecutionMode(),
                task.getProblemId(),
                blindActive ? "Anonymous Candidate" : task.getModelA(),
                blindActive ? "Anonymous Candidate" : task.getModelB(),
                blindActive ? 0.0 : task.getTemperatureA(),
                blindActive ? 0.0 : task.getTemperatureB(),
                task.getFailureMessage(),
                task.getAttemptCount(),
                task.getOwner() == null ? null : task.getOwner().getUsername(),
                task.getCreatedAt(),
                task.getUpdatedAt(),
                task.getStartedAt(),
                task.getCompletedAt(),
                tests,
                responses,
                review == null ? null : PreferenceReviewResponse.from(review),
                task.getLanguage(),
                task.getComparisonMode(),
                blindActive ? "redacted" : task.getProviderA(),
                blindActive ? "redacted" : task.getProviderB(),
                task.isBlindReviewEnabled(),
                blindActive,
                task.isStrategyComparisonExcluded(),
                task.isDuplicateDetected(),
                task.isAiReviewEnabled(),
                task.isRepairEnabled()
        );
    }
}
