package com.evalengine.dto;

import com.evalengine.model.EvalTask;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.PreferenceReview;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

public record EvalTaskResponse(
        Long id, String prompt, String className, EvalTaskStatus status, Instant createdAt,
        List<ModelResponseDto> modelResponses, PreferenceReviewResponse review
) {
    public static EvalTaskResponse from(EvalTask task, PreferenceReview review) {
        var responses = task.getModelResponses().stream()
                .map(ModelResponseDto::from)
                .sorted(Comparator.comparing(ModelResponseDto::variantLabel))
                .toList();
        return new EvalTaskResponse(task.getId(), task.getPrompt(), task.getClassName(), task.getStatus(),
                task.getCreatedAt(), responses, review == null ? null : PreferenceReviewResponse.from(review));
    }
}
