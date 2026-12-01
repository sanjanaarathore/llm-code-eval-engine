package com.evalengine.service.llm;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** Provides deterministic Java fixtures for development without a remote model. */
@Service
@ConditionalOnProperty(prefix = "eval.llm", name = "mode", havingValue = "mock", matchIfMissing = true)
public class MockLlmClient implements LlmClient {

    /** Returns one of two fixed sum implementations based on the requested temperature. */
    @Override
    public String generateCode(String prompt, String className, String modelName, double temperature) {
        // Both fixtures sum the same input. The lower-temperature variant uses a constant-time formula.
        return temperature < 0.5 ? """
                public class %s {
                    public static void main(String[] args) {
                        long limit = 1000;
                        System.out.println(limit * (limit + 1) / 2);
                    }
                }
                """.formatted(className) : """
                public class %s {
                    public static void main(String[] args) {
                        long total = 0;
                        for (int value = 1; value <= 1000; value++) {
                            total += value;
                        }
                        System.out.println(total);
                    }
                }
                """.formatted(className);
    }
}
