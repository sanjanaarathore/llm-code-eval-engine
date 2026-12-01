package com.evalengine.dto;

import com.evalengine.model.ModelResponse;

public record ModelResponseDto(
        Long id, String variantLabel, String modelName, String generatedCode,
        boolean compiled, boolean passed, String stdout, String errorMessage, long executionTimeMs
) {
    public static ModelResponseDto from(ModelResponse response) {
        return new ModelResponseDto(response.getId(), response.getVariantLabel(), response.getModelName(),
                response.getGeneratedCode(), response.isCompiled(), response.isPassed(), response.getStdout(),
                response.getErrorMessage(), response.getExecutionTimeMs());
    }
}
