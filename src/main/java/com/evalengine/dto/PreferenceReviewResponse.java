package com.evalengine.dto;

import com.evalengine.model.PreferenceReview;

import java.time.Instant;

public record PreferenceReviewResponse(
        Long id, String preferredVariant, int readabilityScore, int efficiencyScore, String rationale, Instant reviewedAt
) {
    public static PreferenceReviewResponse from(PreferenceReview review) {
        return new PreferenceReviewResponse(review.getId(), review.getPreferredVariant(), review.getReadabilityScore(),
                review.getEfficiencyScore(), review.getRationale(), review.getReviewedAt());
    }
}
