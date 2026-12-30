package com.evalengine.service.llm;

import com.evalengine.model.ExecutionMode;

/** Generates standalone Java 21 candidate solutions for evaluation. */
public interface LlmClient {

    /**
     * Generates a candidate for the specified prompt, entry-point class, model, sampling temperature,
     * optional catalog problem ID, and variant label ("A" or "B").
     */
    GenerationResult generateCode(String prompt, String className, String modelName,
                                  double temperature, String problemId, String variantLabel);

    /** Reports whether this client uses demo fixtures, live remote API, or local Ollama. */
    ExecutionMode executionMode();
}
