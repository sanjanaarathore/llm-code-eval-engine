package com.evalengine.service.llm;

public record GenerationResult(
        String rawText,
        String modelName,
        long latencyMs,
        Integer promptTokens,
        Integer completionTokens,
        Integer totalTokens,
        boolean demoMode
) {
}
