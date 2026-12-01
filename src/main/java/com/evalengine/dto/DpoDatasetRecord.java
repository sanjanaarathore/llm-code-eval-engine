package com.evalengine.dto;

public record DpoDatasetRecord(
        String prompt, String chosen, String rejected, int readabilityScore, int efficiencyScore, String rationale
) {
}
