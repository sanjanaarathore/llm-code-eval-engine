package com.evalengine.dto;

public record SftDatasetRecord(
        String prompt,
        String completion,
        String model,
        String executionMode,
        boolean passed
) {
    public SftDatasetRecord(String prompt, String completion) {
        this(prompt, completion, null, null, false);
    }
}
