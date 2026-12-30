package com.evalengine.dto;

import com.evalengine.model.EvalTask;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.ExecutionMode;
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
        PreferenceReviewResponse review
) {
    public static EvalTaskResponse from(EvalTask task, PreferenceReview review) {
        var responses = task.getModelResponses().stream()
                .map(ModelResponseDto::from)
                .sorted(Comparator.comparing(ModelResponseDto::variantLabel))
                .toList();
        var tests = task.getTestCases().stream()
                .map(TestCaseDto.TestCaseView::from)
                .sorted(Comparator.comparingInt(TestCaseDto.TestCaseView::ordinalIndex))
                .toList();
        return new EvalTaskResponse(
                task.getId(),
                task.getPrompt(),
                task.getClassName(),
                task.getStatus(),
                task.getExecutionMode(),
                task.getProblemId(),
                task.getModelA(),
                task.getModelB(),
                task.getTemperatureA(),
                task.getTemperatureB(),
                task.getFailureMessage(),
                task.getAttemptCount(),
                task.getOwner() == null ? null : task.getOwner().getUsername(),
                task.getCreatedAt(),
                task.getUpdatedAt(),
                task.getStartedAt(),
                task.getCompletedAt(),
                tests,
                responses,
                review == null ? null : PreferenceReviewResponse.from(review)
        );
    }
}
