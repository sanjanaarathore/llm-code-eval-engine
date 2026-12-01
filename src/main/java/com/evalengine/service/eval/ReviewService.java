package com.evalengine.service.eval;

import com.evalengine.dto.PreferenceReviewResponse;
import com.evalengine.dto.SubmitReviewRequest;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.PreferenceReview;
import com.evalengine.repository.EvalTaskRepository;
import com.evalengine.repository.PreferenceReviewRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Applies human reviews to evaluated tasks. */
@Service
public class ReviewService {

    private final EvalTaskRepository tasks;
    private final PreferenceReviewRepository reviews;

    /** Creates the review service with task and review repositories. */
    public ReviewService(EvalTaskRepository tasks, PreferenceReviewRepository reviews) {
        this.tasks = tasks;
        this.reviews = reviews;
    }

    /**
     * Saves a review and marks its task reviewed in one transaction.
     * Tasks that have already been reviewed or are still pending produce a conflict.
     */
    @Transactional
    public PreferenceReviewResponse submit(long taskId, SubmitReviewRequest request) {
        var task = tasks.findByIdForReview(taskId).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Evaluation task " + taskId + " was not found."));
        if (task.getStatus() != EvalTaskStatus.EVALUATED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only evaluated tasks can receive a review.");
        }

        var review = new PreferenceReview();
        review.setEvalTask(task);
        review.setPreferredVariant(request.preferredVariant());
        review.setReadabilityScore(request.readabilityScore());
        review.setEfficiencyScore(request.efficiencyScore());
        review.setRationale(request.rationale());
        var savedReview = reviews.save(review);
        task.setStatus(EvalTaskStatus.REVIEWED);
        return PreferenceReviewResponse.from(savedReview);
    }
}
