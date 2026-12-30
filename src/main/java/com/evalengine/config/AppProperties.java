package com.evalengine.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;
import java.util.List;

@ConfigurationProperties(prefix = "eval")
public record AppProperties(
        String appVersion,
        LlmProperties llm,
        SandboxProperties sandbox,
        CorsProperties cors,
        RateLimitProperties rateLimit,
        DemoProperties demo
) {
    public record LlmProperties(
            String mode,
            String apiUrl,
            String apiKey,
            boolean allowInsecureHttp,
            String modelA,
            String modelB,
            String availableModels,
            int maxRetries,
            long retryBaseDelayMs,
            int timeoutSeconds
    ) {
        public List<String> parsedAvailableModels() {
            if (availableModels == null || availableModels.isBlank()) {
                return List.of(modelA, modelB).stream().distinct().toList();
            }
            return Arrays.stream(availableModels.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .distinct()
                    .toList();
        }
    }

    public record SandboxProperties(
            String mode,
            String workerUrl,
            String workerToken,
            int compileTimeoutSeconds,
            int execTimeoutSeconds,
            int maxOutputBytes,
            int maxConcurrency
    ) {
    }

    public record CorsProperties(String allowedOrigins) {
        public List<String> parsedAllowedOrigins() {
            if (allowedOrigins == null || allowedOrigins.isBlank()) {
                return List.of();
            }
            return Arrays.stream(allowedOrigins.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
        }
    }

    public record RateLimitProperties(
            boolean enabled,
            int authMaxPerMinute,
            int evalMaxPerMinute
    ) {
    }

    public record DemoProperties(
            boolean seedEnabled,
            String userUsername,
            String userEmail,
            String userPassword,
            String reviewerUsername,
            String reviewerEmail,
            String reviewerPassword
    ) {
    }
}
