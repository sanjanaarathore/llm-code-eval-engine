package com.evalengine.service.llm;

/** Generates standalone Java candidates for evaluation. */
public interface LlmClient {

    /**
     * Generates a candidate for the specified prompt, entry-point class, model, and sampling temperature.
     * The returned text may contain Markdown fences.
     */
    String generateCode(String prompt, String className, String modelName, double temperature);
}
