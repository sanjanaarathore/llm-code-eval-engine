package com.evalengine.dto;

public record DpoDatasetRecord(
        String prompt,
        String chosen,
        String rejected,
        int readabilityScore,
        int efficiencyScore,
        int correctnessScore,
        int maintainabilityScore,
        String rationale,
        String chosenModel,
        String rejectedModel,
        String executionMode,
        boolean chosenPassed,
        boolean rejectedPassed
) {
}
