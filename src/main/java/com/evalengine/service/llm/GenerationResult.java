package com.evalengine.service.llm;

public record GenerationResult(
        String rawText,
        String modelName,
        String returnedModel,
        String finishReason,
        String requestId,
        String promptTemplateVersion,
        String strategyLabel,
        long latencyMs,
        Integer promptTokens,
        Integer completionTokens,
        Integer totalTokens,
        boolean demoMode
) {
    /** Backward-compatible constructor preserving existing callers and tests. */
    public GenerationResult(String rawText,
                            String modelName,
                            long latencyMs,
                            Integer promptTokens,
                            Integer completionTokens,
                            Integer totalTokens,
                            boolean demoMode) {
        this(rawText, modelName, modelName, null, null, "v1", null,
                latencyMs, promptTokens, completionTokens, totalTokens, demoMode);
    }
}
