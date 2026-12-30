package com.evalengine.service.llm;

import com.evalengine.model.ExecutionMode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Provides deterministic, clearly labeled offline demonstration solutions for 10 curated Java problems.
 * Unsupported prompts fail cleanly with guidance instead of returning unrelated summation code.
 */
@Service
@ConditionalOnProperty(prefix = "eval.llm", name = "mode", havingValue = "mock", matchIfMissing = true)
public class MockLlmClient implements LlmClient {

    @Override
    public GenerationResult generateCode(String prompt, String className, String modelName,
                                         double temperature, String problemId, String variantLabel) {
        long start = System.nanoTime();
        var matched = DemoProblemCatalog.matchPrompt(prompt, problemId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Offline demo mode only includes deterministic fixtures for: "
                                + DemoProblemCatalog.availableTitlesSummary()
                                + ". Select a catalog problem or configure EVAL_LLM_MODE=live or ollama."));

        boolean useVariantA = variantLabel != null
                ? "A".equalsIgnoreCase(variantLabel)
                : temperature < 0.5;
        String code = useVariantA ? matched.renderA(className) : matched.renderB(className);
        long latencyMs = Math.max(1L, (System.nanoTime() - start) / 1_000_000L);
        return new GenerationResult(code, modelName, latencyMs, null, null, null, true);
    }

    @Override
    public ExecutionMode executionMode() {
        return ExecutionMode.DEMO;
    }
}
