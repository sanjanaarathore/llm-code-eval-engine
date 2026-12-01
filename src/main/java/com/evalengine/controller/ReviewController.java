package com.evalengine.controller;

import com.evalengine.dto.PreferenceReviewResponse;
import com.evalengine.dto.SubmitReviewRequest;
import com.evalengine.service.eval.ReviewService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Accepts human preference reviews for completed evaluations. */
@RestController
public class ReviewController {

    private final ReviewService reviews;

    /** Creates the controller with the review service. */
    public ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    /** Submits a preference and rubric scores and returns the saved review. */
    @PostMapping("/api/evals/{id}/review")
    @ResponseStatus(HttpStatus.CREATED)
    public PreferenceReviewResponse submit(@PathVariable long id, @Valid @RequestBody SubmitReviewRequest request) {
        return reviews.submit(id, request);
    }
}
