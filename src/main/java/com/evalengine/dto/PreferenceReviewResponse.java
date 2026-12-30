package com.evalengine.dto;

import com.evalengine.model.PreferenceReview;

import java.time.Instant;

public record PreferenceReviewResponse(
        Long id,
        String preferredVariant,
        int readabilityScore,
        int efficiencyScore,
        int correctnessScore,
        int maintainabilityScore,
        String rationale,
        String reviewerUsername,
        Instant reviewedAt,
        boolean blind,
        boolean presentedOrderSwapped,
        boolean authorReview
) {
    public static PreferenceReviewResponse from(PreferenceReview review) {
        return new PreferenceReviewResponse(
                review.getId(),
                review.getPreferredVariant(),
                review.getReadabilityScore(),
                review.getEfficiencyScore(),
                review.getCorrectnessScore(),
                review.getMaintainabilityScore(),
                review.getRationale(),
                review.getReviewer() == null ? null : review.getReviewer().getUsername(),
                review.getReviewedAt(),
                review.isBlind(),
                review.isPresentedOrderSwapped(),
                review.isAuthorReview()
        );
    }
}
