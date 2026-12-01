package com.evalengine.service.llm;

public interface LlmClient {

    String generateCode(String prompt, String className, String modelName, double temperature);
}
