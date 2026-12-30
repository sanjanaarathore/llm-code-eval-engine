package com.evalengine.service.llm;

import com.evalengine.config.AppProperties;
import com.evalengine.model.ExecutionMode;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Generates Java 21 solutions via OpenAI-compatible Chat Completions endpoints
 * (local Ollama {@code /v1/chat/completions} or explicit HTTPS cloud providers).
 *
 * <p>Plain HTTP is strictly restricted to approved local Ollama destinations
 * ({@code localhost}, {@code 127.0.0.1}, {@code ::1}, {@code host.docker.internal}, {@code ollama}).
 * All external hosts must use HTTPS.
 */
@Service
@ConditionalOnExpression("'${eval.llm.mode:mock}' == 'live' || '${eval.llm.mode:mock}' == 'ollama'")
public class OpenAiCompatibleLlmClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleLlmClient.class);

    public static final String TEMPLATE_MODEL_COMPARE = "model-compare-v1";
    public static final String TEMPLATE_STRATEGY_READABLE = "strategy-readable-v1";
    public static final String TEMPLATE_STRATEGY_EFFICIENT = "strategy-efficient-v1";

    private static final Set<String> APPROVED_LOCAL_HTTP_HOSTS = Set.of(
            "localhost", "127.0.0.1", "host.docker.internal", "ollama", "::1", "[::1]"
    );

    private final RestClient client;
    private final URI endpoint;
    private final ExecutionMode mode;
    private final int maxRetries;
    private final long retryBaseDelayMs;
    private final int maxOutputTokens;
    private final String comparisonMode;

    @Autowired
    public OpenAiCompatibleLlmClient(AppProperties properties) {
        var llm = properties.llm();
        var requestFactory = new SimpleClientHttpRequestFactory();
        int timeoutMs = Math.max(5, llm.timeoutSeconds()) * 1000;
        requestFactory.setConnectTimeout(Duration.ofSeconds(10));
        requestFactory.setReadTimeout(Duration.ofMillis(timeoutMs));

        var modeValue = llm.mode() == null ? "live" : llm.mode().trim().toLowerCase(Locale.ROOT);
        this.mode = "ollama".equals(modeValue) ? ExecutionMode.OLLAMA : ExecutionMode.LIVE;
        this.endpoint = validateEndpoint(URI.create(llm.apiUrl()), this.mode);
        this.maxRetries = Math.max(0, Math.min(4, llm.maxRetries()));
        this.retryBaseDelayMs = Math.max(100L, Math.min(5000L, llm.retryBaseDelayMs()));
        this.maxOutputTokens = Math.max(128, Math.min(8192, llm.maxOutputTokens()));
        this.comparisonMode = llm.comparisonMode() == null ? "strategy" : llm.comparisonMode().trim().toLowerCase(Locale.ROOT);

        String apiKey = llm.apiKey() == null ? "" : llm.apiKey().trim();
        if (this.mode == ExecutionMode.LIVE && apiKey.isBlank()) {
            throw new IllegalArgumentException("Live LLM mode requires EVAL_LLM_API_KEY to be set.");
        }

        var builder = RestClient.builder().requestFactory(requestFactory);
        if (!apiKey.isBlank()) {
            builder.defaultHeaders(headers -> headers.setBearerAuth(apiKey));
        }
        this.client = builder.build();
    }

    /** Constructor for deterministic contract tests using MockRestServiceServer. */
    public OpenAiCompatibleLlmClient(RestClient.Builder builder, URI endpoint, String apiKey,
                                     ExecutionMode mode, boolean allowInsecureHttp,
                                     int maxRetries, long retryBaseDelayMs) {
        this(builder, endpoint, apiKey, mode, maxRetries, retryBaseDelayMs, 1536, "strategy");
    }

    public OpenAiCompatibleLlmClient(RestClient.Builder builder, URI endpoint, String apiKey,
                                     ExecutionMode mode, int maxRetries, long retryBaseDelayMs,
                                     int maxOutputTokens, String comparisonMode) {
        this.mode = mode;
        this.endpoint = validateEndpoint(endpoint, mode);
        this.maxRetries = Math.max(0, Math.min(4, maxRetries));
        this.retryBaseDelayMs = Math.max(0L, Math.min(5000L, retryBaseDelayMs));
        this.maxOutputTokens = Math.max(64, Math.min(8192, maxOutputTokens));
        this.comparisonMode = comparisonMode == null ? "strategy" : comparisonMode.trim().toLowerCase(Locale.ROOT);
        if (mode == ExecutionMode.LIVE && (apiKey == null || apiKey.isBlank())) {
            throw new IllegalArgumentException("Live LLM mode requires an API key.");
        }
        if (apiKey != null && !apiKey.isBlank()) {
            builder.defaultHeaders(headers -> headers.setBearerAuth(apiKey));
        }
        this.client = builder.build();
    }

    public static boolean isApprovedLocalHttpHost(String host) {
        if (host == null || host.isBlank()) {
            return false;
        }
        return APPROVED_LOCAL_HTTP_HOSTS.contains(host.trim().toLowerCase(Locale.ROOT));
    }

    public static URI validateEndpoint(URI uri, ExecutionMode mode) {
        if (uri == null || !uri.isAbsolute() || uri.getHost() == null || uri.getScheme() == null) {
            throw new IllegalArgumentException("LLM API URL must be an absolute URL with a valid host.");
        }
        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        if ("https".equals(scheme)) {
            return uri;
        }
        if ("http".equals(scheme) && mode == ExecutionMode.OLLAMA && isApprovedLocalHttpHost(uri.getHost())) {
            return uri;
        }
        throw new IllegalArgumentException(
                "LLM API URL must use HTTPS. Plain HTTP is allowed only for approved local Ollama hosts "
                        + "(localhost, 127.0.0.1, host.docker.internal, ollama).");
    }

    @Override
    public GenerationResult generateCode(String prompt, String className, String modelName,
                                         double temperature, String problemId, String variantLabel) {
        return generateCode(prompt, className, modelName, temperature, problemId, variantLabel, this.comparisonMode);
    }

    public GenerationResult generateCode(String prompt, String className, String modelName,
                                         double temperature, String problemId, String variantLabel,
                                         String effectiveComparisonMode) {
        boolean isStrategy = "strategy".equalsIgnoreCase(effectiveComparisonMode);
        String templateVersion;
        String strategyLabel;
        String strategyDirective;

        if (isStrategy && "A".equalsIgnoreCase(variantLabel)) {
            templateVersion = TEMPLATE_STRATEGY_READABLE;
            strategyLabel = "readable";
            strategyDirective = "Prioritize straightforward, readable, easy-to-audit Java 21 code with clear variable names and minimal cleverness.";
        } else if (isStrategy && "B".equalsIgnoreCase(variantLabel)) {
            templateVersion = TEMPLATE_STRATEGY_EFFICIENT;
            strategyLabel = "efficient";
            strategyDirective = "Prioritize algorithmic efficiency using appropriate data structures, fast I/O when helpful, and low time/space complexity while handling edge cases.";
        } else {
            templateVersion = TEMPLATE_MODEL_COMPARE;
            strategyLabel = "standard";
            strategyDirective = "Write a clean, correct Java 21 solution that handles all edge cases accurately.";
        }

        String systemPrompt = """
                Return only Java 21 source code for a single standalone program.
                Rules:
                - Do NOT include a package declaration.
                - Declare `public class %s` with `public static void main(String[] args)`.
                - Read input strictly from System.in and write only the requested answer to System.out.
                - Do NOT print interactive prompts, labels, or explanations.
                - Use only the Java 21 standard library.
                - %s
                """.formatted(className, strategyDirective);

        var request = new ChatRequest(
                modelName,
                temperature,
                maxOutputTokens,
                false,
                List.of(new Message("system", systemPrompt), new Message("user", prompt))
        );

        long start = System.nanoTime();
        ChatResponse response = callWithRetries(request, modelName);
        long latencyMs = Math.max(1L, (System.nanoTime() - start) / 1_000_000L);

        if (response == null || response.choices() == null || response.choices().isEmpty()) {
            throw new IllegalStateException("The LLM response did not contain any completion choices.");
        }
        Choice first = response.choices().getFirst();
        var message = first.message();
        if (message == null || message.content() == null || message.content().isBlank()) {
            throw new IllegalStateException("The LLM response did not contain generated source code.");
        }

        Usage usage = response.usage();
        String returnedModel = (response.model() == null || response.model().isBlank()) ? modelName : response.model().trim();
        return new GenerationResult(
                message.content(),
                modelName,
                returnedModel,
                first.finishReason(),
                response.id(),
                templateVersion,
                strategyLabel,
                latencyMs,
                usage == null ? null : usage.promptTokens(),
                usage == null ? null : usage.completionTokens(),
                usage == null ? null : usage.totalTokens(),
                false
        );
    }

    /** Generates a generic non-code JSON/text completion (used by connection checks, test proposals, or AI reviewer). */
    public ChatCompletionOutcome completeText(String systemPrompt, String userPrompt, String modelName,
                                              double temperature, int tokenBudget) {
        int clampedTokens = Math.max(32, Math.min(maxOutputTokens, tokenBudget));
        var request = new ChatRequest(
                modelName,
                temperature,
                clampedTokens,
                false,
                List.of(new Message("system", systemPrompt), new Message("user", userPrompt))
        );
        long start = System.nanoTime();
        ChatResponse response = callWithRetries(request, modelName);
        long latencyMs = Math.max(1L, (System.nanoTime() - start) / 1_000_000L);
        if (response == null || response.choices() == null || response.choices().isEmpty()) {
            throw new IllegalStateException("Provider returned no completion choices.");
        }
        Choice first = response.choices().getFirst();
        String text = first.message() == null || first.message().content() == null ? "" : first.message().content();
        Usage usage = response.usage();
        return new ChatCompletionOutcome(
                text,
                response.model() == null || response.model().isBlank() ? modelName : response.model(),
                first.finishReason(),
                response.id(),
                latencyMs,
                usage == null ? null : usage.promptTokens(),
                usage == null ? null : usage.completionTokens(),
                usage == null ? null : usage.totalTokens()
        );
    }

    public URI endpoint() {
        return endpoint;
    }

    public String comparisonMode() {
        return comparisonMode;
    }

    @Override
    public ExecutionMode executionMode() {
        return mode;
    }

    private ChatResponse callWithRetries(ChatRequest request, String modelName) {
        int attempt = 0;
        while (true) {
            attempt++;
            try {
                return client.post()
                        .uri(endpoint)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(request)
                        .retrieve()
                        .body(ChatResponse.class);
            } catch (RestClientResponseException exception) {
                int code = exception.getStatusCode().value();
                boolean retryable = code == 429 || code == 502 || code == 503 || code == 504;
                if (!retryable || attempt > maxRetries) {
                    log.warn("LLM provider returned HTTP {} for model {} on attempt {}", code, modelName, attempt);
                    String detail = code == 429
                            ? "LLM provider rate limit reached (HTTP 429). Please retry later."
                            : code == 404
                                    ? "Model '" + modelName + "' or endpoint was not found (HTTP 404). Verify model is installed."
                                    : "LLM provider request failed with HTTP " + code + ".";
                    throw new IllegalStateException(detail, exception);
                }
                sleepBeforeRetry(attempt, exception.getResponseHeaders());
            } catch (ResourceAccessException exception) {
                // Avoid blind retries on chargeable cloud timeouts where completion status is uncertain.
                boolean canRetryTimeout = mode == ExecutionMode.OLLAMA && attempt <= maxRetries;
                if (!canRetryTimeout) {
                    log.warn("LLM provider network/timeout error for model {} on attempt {}", modelName, attempt);
                    throw new IllegalStateException("LLM provider request timed out or could not be reached.", exception);
                }
                sleepBeforeRetry(attempt, null);
            }
        }
    }

    private void sleepBeforeRetry(int attempt, HttpHeaders headers) {
        long delayMs = retryBaseDelayMs * (1L << Math.min(attempt - 1, 4));
        if (headers != null && headers.getFirst("Retry-After") != null) {
            try {
                long retryAfterSec = Long.parseLong(headers.getFirst("Retry-After").trim());
                delayMs = Math.max(delayMs, Math.min(retryAfterSec * 1000L, 10_000L));
            } catch (NumberFormatException ignored) {
                // Ignore HTTP-date Retry-After headers and use exponential backoff.
            }
        }
        long jitter = retryBaseDelayMs == 0 ? 0 : ThreadLocalRandom.current().nextLong(0, 150);
        if (delayMs + jitter == 0) {
            return;
        }
        try {
            Thread.sleep(delayMs + jitter);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while retrying LLM provider request.", interrupted);
        }
    }

    public record ChatCompletionOutcome(
            String content,
            String returnedModel,
            String finishReason,
            String requestId,
            long latencyMs,
            Integer promptTokens,
            Integer completionTokens,
            Integer totalTokens
    ) {
    }

    private record ChatRequest(
            String model,
            double temperature,
            @JsonProperty("max_tokens") int maxTokens,
            boolean stream,
            List<Message> messages
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ChatResponse(String id, String model, List<Choice> choices, Usage usage) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Choice(
            Message message,
            @JsonProperty("finish_reason") String finishReason
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Message(String role, String content) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Usage(
            @JsonProperty("prompt_tokens") Integer promptTokens,
            @JsonProperty("completion_tokens") Integer completionTokens,
            @JsonProperty("total_tokens") Integer totalTokens
    ) {
    }
}
