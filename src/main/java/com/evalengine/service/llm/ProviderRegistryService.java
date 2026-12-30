package com.evalengine.service.llm;

import com.evalengine.config.AppProperties;
import com.evalengine.model.ExecutionMode;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Server-controlled provider registry, Ollama model discovery, and explicit connection/inference probes.
 *
 * <p>No arbitrary user-supplied URLs or API keys are ever accepted from the browser. Cloud provider
 * profiles remain disabled and marked {@code unverified} until explicitly configured server-side
 * and verified with a real call.
 */
@Service
public class ProviderRegistryService {

    public record ProviderProfile(
            String id,
            String displayName,
            String protocol,
            String endpoint,
            boolean enabled,
            boolean verified,
            boolean local,
            boolean requiresApiKey,
            List<String> allowedModels,
            String notes,
            String docsUrl
    ) {
    }

    public record DiscoveredModel(String name, String digest, Long sizeBytes) {
    }

    public record ConnectionCheckResult(
            String providerId,
            boolean serviceReachable,
            boolean modelInstalled,
            boolean inferenceSucceeded,
            String targetModel,
            String message,
            String modelDigest,
            Long latencyMs,
            Instant checkedAt,
            List<DiscoveredModel> discoveredModels
    ) {
    }

    private final AppProperties properties;
    private final LlmClient llmClient;
    private final RestClient probeClient;
    private final AtomicReference<ConnectionCheckResult> lastCheck = new AtomicReference<>();

    @Autowired
    public ProviderRegistryService(AppProperties properties, LlmClient llmClient) {
        this.properties = properties;
        this.llmClient = llmClient;
        var rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(Duration.ofSeconds(4));
        int timeout = properties.llm() == null ? 180 : properties.llm().timeoutSeconds();
        rf.setReadTimeout(Duration.ofSeconds(Math.min(180, Math.max(15, timeout))));
        this.probeClient = RestClient.builder().requestFactory(rf).build();
    }

    public List<ProviderProfile> listProfiles() {
        var llm = properties.llm();
        ExecutionMode mode = llmClient.executionMode();
        boolean hasKey = llm.apiKey() != null && !llm.apiKey().isBlank();
        List<String> configuredModels = llm.parsedAvailableModels();

        List<ProviderProfile> profiles = new ArrayList<>();
        profiles.add(new ProviderProfile(
                "demo-catalog",
                "Offline Demo Catalog",
                "fixture",
                "built-in",
                mode == ExecutionMode.DEMO,
                true,
                true,
                false,
                List.of("demo-fast", "demo-readable"),
                "10 deterministic Java problem pairs executed by the real sandbox worker.",
                "https://github.com/sanjanaarathore/llm-code-eval-engine"
        ));
        profiles.add(new ProviderProfile(
                "ollama",
                "Local Ollama",
                "openai-compatible",
                mode == ExecutionMode.OLLAMA ? sanitizeUrl(llm.apiUrl()) : "http://host.docker.internal:11434/v1/chat/completions",
                mode == ExecutionMode.OLLAMA,
                lastCheck.get() != null && lastCheck.get().inferenceSucceeded() && "ollama".equals(lastCheck.get().providerId()),
                true,
                false,
                mode == ExecutionMode.OLLAMA ? configuredModels : List.of("qwen2.5-coder:3b"),
                "Primary local AI experience using qwen2.5-coder:3b (and optional Llama/Qwen tags if installed). No API fee.",
                "https://ollama.com/library/qwen2.5-coder"
        ));
        profiles.add(new ProviderProfile(
                "openai",
                "OpenAI (Optional Cloud)",
                "openai-compatible",
                "https://api.openai.com/v1/chat/completions",
                mode == ExecutionMode.LIVE && llm.apiUrl().contains("api.openai.com") && hasKey,
                false,
                false,
                true,
                mode == ExecutionMode.LIVE && llm.apiUrl().contains("api.openai.com") ? configuredModels : List.of(),
                "Disabled by default. Requires EVAL_LLM_MODE=live and server-side EVAL_LLM_API_KEY.",
                "https://platform.openai.com/docs/api-reference/chat"
        ));
        profiles.add(new ProviderProfile(
                "openrouter",
                "OpenRouter (Optional Cloud)",
                "openai-compatible",
                "https://openrouter.ai/api/v1/chat/completions",
                mode == ExecutionMode.LIVE && llm.apiUrl().contains("openrouter.ai") && hasKey,
                false,
                false,
                true,
                mode == ExecutionMode.LIVE && llm.apiUrl().contains("openrouter.ai") ? configuredModels : List.of(),
                "Disabled by default. OpenAI-compatible multi-model HTTPS gateway.",
                "https://openrouter.ai/docs"
        ));
        profiles.add(new ProviderProfile(
                "deepseek",
                "DeepSeek (Optional Cloud)",
                "openai-compatible",
                "https://api.deepseek.com/v1/chat/completions",
                mode == ExecutionMode.LIVE && llm.apiUrl().contains("api.deepseek.com") && hasKey,
                false,
                false,
                true,
                mode == ExecutionMode.LIVE && llm.apiUrl().contains("api.deepseek.com") ? configuredModels : List.of(),
                "Disabled by default. OpenAI-compatible HTTPS API.",
                "https://api-docs.deepseek.com/"
        ));
        profiles.add(new ProviderProfile(
                "gemini-compat",
                "Google Gemini OpenAI-Compat (Optional)",
                "openai-compatible",
                "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
                mode == ExecutionMode.LIVE && llm.apiUrl().contains("generativelanguage.googleapis.com") && hasKey,
                false,
                false,
                true,
                mode == ExecutionMode.LIVE && llm.apiUrl().contains("generativelanguage.googleapis.com") ? configuredModels : List.of(),
                "Disabled by default. Unverified until a live server-configured call succeeds.",
                "https://ai.google.dev/gemini-api/docs/openai"
        ));
        profiles.add(new ProviderProfile(
                "mistral",
                "Mistral AI (Optional Cloud)",
                "openai-compatible",
                "https://api.mistral.ai/v1/chat/completions",
                mode == ExecutionMode.LIVE && llm.apiUrl().contains("api.mistral.ai") && hasKey,
                false,
                false,
                true,
                mode == ExecutionMode.LIVE && llm.apiUrl().contains("api.mistral.ai") ? configuredModels : List.of(),
                "Disabled by default. Unverified until a live server-configured call succeeds.",
                "https://docs.mistral.ai/api/"
        ));
        profiles.add(new ProviderProfile(
                "anthropic",
                "Anthropic Claude (Adapter Ready)",
                "anthropic-messages",
                "https://api.anthropic.com/v1/messages",
                false,
                false,
                false,
                true,
                List.of(),
                "Requires dedicated server-side Anthropic Messages API adapter/gateway; disabled by default and unverified.",
                "https://docs.anthropic.com/en/api/messages"
        ));
        return profiles;
    }

    public boolean isModelAllowed(String modelName) {
        if (modelName == null || modelName.isBlank()) {
            return true;
        }
        String trimmed = modelName.trim();
        var allowed = properties.llm().parsedAvailableModels();
        if (allowed.contains(trimmed)) {
            return true;
        }
        // In Ollama mode, also allow models confirmed installed during live discovery.
        var last = lastCheck.get();
        if (llmClient.executionMode() == ExecutionMode.OLLAMA && last != null && last.discoveredModels() != null) {
            return last.discoveredModels().stream().anyMatch(m -> m.name().equals(trimmed));
        }
        return false;
    }

    public ConnectionCheckResult discoverOllama(boolean runInferenceSmokeTest) {
        Instant now = Instant.now();
        String activeModel = properties.llm().modelA();
        if (llmClient.executionMode() != ExecutionMode.OLLAMA) {
            return new ConnectionCheckResult(
                    llmClient.executionMode().name().toLowerCase(Locale.ROOT),
                    llmClient.executionMode() == ExecutionMode.DEMO,
                    llmClient.executionMode() == ExecutionMode.DEMO,
                    false,
                    activeModel,
                    llmClient.executionMode() == ExecutionMode.DEMO
                            ? "Running in offline demo catalog mode (Ollama is not active)."
                            : "Running in explicit cloud mode. Paid inference probes are never triggered automatically.",
                    null, null, now, List.of()
            );
        }

        URI apiUri = OpenAiCompatibleLlmClient.validateEndpoint(URI.create(properties.llm().apiUrl()), ExecutionMode.OLLAMA);
        URI tagsUri = URI.create(apiUri.getScheme() + "://" + apiUri.getAuthority() + "/api/tags");

        List<DiscoveredModel> models = new ArrayList<>();
        boolean reachable = false;
        String digest = null;
        boolean installed = false;
        try {
            OllamaTagsResponse tags = probeClient.get().uri(tagsUri).retrieve().body(OllamaTagsResponse.class);
            reachable = true;
            if (tags != null && tags.models() != null) {
                for (var m : tags.models()) {
                    models.add(new DiscoveredModel(m.name(), m.digest(), m.size()));
                    if (m.name() != null && m.name().equals(activeModel)) {
                        installed = true;
                        digest = m.digest();
                    }
                }
            }
        } catch (Exception ex) {
            var failed = new ConnectionCheckResult(
                    "ollama", false, false, false, activeModel,
                    "Ollama endpoint is unreachable at " + sanitizeUrl(tagsUri.toString()) + ". Verify Ollama is running and reachable from the backend container.",
                    null, null, now, List.of()
            );
            lastCheck.set(failed);
            return failed;
        }

        if (!installed) {
            var missing = new ConnectionCheckResult(
                    "ollama", true, false, false, activeModel,
                    "Ollama is reachable, but model '" + activeModel + "' is not installed. Run: ollama pull " + activeModel,
                    null, null, now, models
            );
            lastCheck.set(missing);
            return missing;
        }

        if (!runInferenceSmokeTest) {
            var discovered = new ConnectionCheckResult(
                    "ollama", true, true,
                    lastCheck.get() != null && lastCheck.get().inferenceSucceeded(),
                    activeModel,
                    "Ollama is reachable and model '" + activeModel + "' is installed. Run 'Test Inference' to verify actual generation.",
                    digest, null, now, models
            );
            lastCheck.set(discovered);
            return discovered;
        }

        if (llmClient instanceof OpenAiCompatibleLlmClient openAiClient) {
            try {
                var outcome = openAiClient.completeText(
                        "Reply with exactly OK.",
                        "Confirm readiness by outputting OK.",
                        activeModel,
                        0.0,
                        16
                );
                var ok = new ConnectionCheckResult(
                        "ollama", true, true, true, activeModel,
                        "Verified live local inference with '" + outcome.returnedModel() + "' in " + outcome.latencyMs() + " ms.",
                        digest, outcome.latencyMs(), now, models
                );
                lastCheck.set(ok);
                return ok;
            } catch (Exception ex) {
                var failInf = new ConnectionCheckResult(
                        "ollama", true, true, false, activeModel,
                        "Ollama model '" + activeModel + "' is installed, but inference check failed: " + safeMessage(ex),
                        digest, null, now, models
                );
                lastCheck.set(failInf);
                return failInf;
            }
        }

        return new ConnectionCheckResult(
                "ollama", true, true, false, activeModel,
                "Ollama client adapter is unavailable.", digest, null, now, models
        );
    }

    public Optional<ConnectionCheckResult> lastConnectionCheck() {
        return Optional.ofNullable(lastCheck.get());
    }

    public String activeProviderId() {
        return switch (llmClient.executionMode()) {
            case DEMO -> "demo-catalog";
            case OLLAMA -> "ollama";
            case LIVE -> "openai-compatible";
        };
    }

    private static String sanitizeUrl(String url) {
        if (url == null) return "";
        try {
            URI u = URI.create(url);
            return u.getScheme() + "://" + u.getAuthority() + u.getPath();
        } catch (Exception ignored) {
            return "(invalid url)";
        }
    }

    private static String safeMessage(Exception ex) {
        String m = ex.getMessage();
        return (m == null || m.isBlank()) ? ex.getClass().getSimpleName() : (m.length() > 300 ? m.substring(0, 300) : m);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record OllamaTagsResponse(List<OllamaModelEntry> models) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record OllamaModelEntry(String name, String digest, Long size) {
    }
}
