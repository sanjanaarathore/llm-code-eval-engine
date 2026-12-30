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
import java.util.concurrent.ThreadLocalRandom;

/**
 * Generates Java 21 solutions via any OpenAI-compatible Chat Completions endpoint
 * (including OpenAI, OpenRouter, or local Ollama `/v1/chat/completions`).
 */
@Service
@ConditionalOnExpression("'${eval.llm.mode:mock}' == 'live' || '${eval.llm.mode:mock}' == 'ollama'")
public class OpenAiCompatibleLlmClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleLlmClient.class);

    private final RestClient client;
    private final URI endpoint;
    private final ExecutionMode mode;
    private final int maxRetries;
    private final long retryBaseDelayMs;

    @Autowired
    public OpenAiCompatibleLlmClient(AppProperties properties) {
        var llm = properties.llm();
        var requestFactory = new SimpleClientHttpRequestFactory();
        int timeoutMs = Math.max(5, llm.timeoutSeconds()) * 1000;
        requestFactory.setConnectTimeout(Duration.ofSeconds(10));
        requestFactory.setReadTimeout(Duration.ofMillis(timeoutMs));

        var modeValue = llm.mode() == null ? "live" : llm.mode().trim().toLowerCase(Locale.ROOT);
        this.mode = "ollama".equals(modeValue) ? ExecutionMode.OLLAMA : ExecutionMode.LIVE;
        this.endpoint = validateEndpoint(URI.create(llm.apiUrl()), llm.allowInsecureHttp() || this.mode == ExecutionMode.OLLAMA);
        this.maxRetries = Math.max(0, Math.min(4, llm.maxRetries()));
        this.retryBaseDelayMs = Math.max(100L, Math.min(5000L, llm.retryBaseDelayMs()));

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

    /** Constructor for unit tests using MockRestServiceServer. */
    public OpenAiCompatibleLlmClient(RestClient.Builder builder, URI endpoint, String apiKey,
                                     ExecutionMode mode, boolean allowInsecureHttp,
                                     int maxRetries, long retryBaseDelayMs) {
        this.mode = mode;
        this.endpoint = validateEndpoint(endpoint, allowInsecureHttp);
        this.maxRetries = Math.max(0, Math.min(4, maxRetries));
        this.retryBaseDelayMs = Math.max(0L, Math.min(5000L, retryBaseDelayMs));
        if (mode == ExecutionMode.LIVE && (apiKey == null || apiKey.isBlank())) {
            throw new IllegalArgumentException("Live LLM mode requires an API key.");
        }
        if (apiKey != null && !apiKey.isBlank()) {
            builder.defaultHeaders(headers -> headers.setBearerAuth(apiKey));
        }
        this.client = builder.build();
    }

    private static URI validateEndpoint(URI uri, boolean allowHttp) {
        if (uri == null || !uri.isAbsolute() || uri.getHost() == null || uri.getScheme() == null) {
            throw new IllegalArgumentException("LLM API URL must be an absolute URL with a valid host.");
        }
        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        if ("https".equals(scheme)) {
            return uri;
        }
        if ("http".equals(scheme) && allowHttp) {
            return uri;
        }
        throw new IllegalArgumentException("LLM API URL must use HTTPS (or explicitly enable EVAL_LLM_ALLOW_INSECURE_HTTP for local Ollama).");
    }

    @Override
    public GenerationResult generateCode(String prompt, String className, String modelName,
                                         double temperature, String problemId, String variantLabel) {
        var instructions = """
                Return only Java 21 source for a standalone program. Use no package declaration.
                Declare public class %s with a public static void main(String[] args) entry point.
                Read input from System.in if required and print output to System.out.
                Use only the Java standard library.
                """.formatted(className);
        var request = new ChatRequest(modelName, temperature,
                List.of(new Message("system", instructions), new Message("user", prompt)));

        long start = System.nanoTime();
        ChatResponse response = callWithRetries(request, modelName);
        long latencyMs = Math.max(1L, (System.nanoTime() - start) / 1_000_000L);

        if (response == null || response.choices() == null || response.choices().isEmpty()) {
            throw new IllegalStateException("The LLM response did not contain any completion choices.");
        }
        var message = response.choices().getFirst().message();
        if (message == null || message.content() == null || message.content().isBlank()) {
            throw new IllegalStateException("The LLM response did not contain generated source code.");
        }

        Usage usage = response.usage();
        return new GenerationResult(
                message.content(),
                modelName,
                latencyMs,
                usage == null ? null : usage.promptTokens(),
                usage == null ? null : usage.completionTokens(),
                usage == null ? null : usage.totalTokens(),
                false
        );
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
                    throw new IllegalStateException(
                            code == 429
                                    ? "LLM provider rate limit reached (HTTP 429). Please retry later."
                                    : "LLM provider request failed with HTTP " + code + ".",
                            exception
                    );
                }
                sleepBeforeRetry(attempt, exception.getResponseHeaders());
            } catch (ResourceAccessException exception) {
                if (attempt > maxRetries) {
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
                // Ignore non-numeric HTTP-date Retry-After header and fall back to backoff.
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

    private record ChatRequest(String model, double temperature, List<Message> messages) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ChatResponse(List<Choice> choices, Usage usage) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Choice(Message message) {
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
