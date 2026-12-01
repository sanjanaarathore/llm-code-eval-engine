package com.evalengine.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record SubmitReviewRequest(
        @NotBlank @Pattern(regexp = "A|B|TIE", message = "must be A, B, or TIE") String preferredVariant,
        @Min(1) @Max(5) int readabilityScore,
        @Min(1) @Max(5) int efficiencyScore,
        @NotBlank String rationale
) {
}
