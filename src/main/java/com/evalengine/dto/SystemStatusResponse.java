package com.evalengine.dto;

import com.evalengine.model.ExecutionMode;

import java.util.List;

public record SystemStatusResponse(
        String llmMode,
        ExecutionMode executionMode,
        boolean demoMode,
        boolean demoSeedEnabled,
        String sandboxMode,
        boolean sandboxAvailable,
        String sandboxMessage,
        String databaseType,
        List<String> availableModels,
        String defaultModelA,
        String defaultModelB,
        int compileTimeoutSeconds,
        int execTimeoutSeconds,
        String appVersion,
        String outputComparisonPolicy,
        String comparisonMode,
        int llmMaxConcurrency,
        int llmMaxOutputTokens,
        int llmTimeoutSeconds,
        String activeProviderId,
        boolean ollamaReachable,
        boolean ollamaModelInstalled,
        boolean ollamaInferenceVerified
) {
}
