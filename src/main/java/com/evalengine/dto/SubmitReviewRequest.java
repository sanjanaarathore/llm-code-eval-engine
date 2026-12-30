package com.evalengine.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SubmitReviewRequest(
        @NotBlank @Pattern(regexp = "A|B|TIE", message = "must be A, B, or TIE")
        String preferredVariant,
        @Min(1) @Max(5)
        int readabilityScore,
        @Min(1) @Max(5)
        int efficiencyScore,
        @NotNull @Min(1) @Max(5)
        Integer correctnessScore,
        @NotNull @Min(1) @Max(5)
        Integer maintainabilityScore,
        @NotBlank @Size(max = 4000, message = "must not exceed 4000 characters")
        String rationale
) {
    public SubmitReviewRequest(String preferredVariant, int readabilityScore, int efficiencyScore, String rationale) {
        this(preferredVariant, readabilityScore, efficiencyScore, readabilityScore, efficiencyScore, rationale);
    }
}
