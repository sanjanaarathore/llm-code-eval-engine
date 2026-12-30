package com.evalengine.service.eval;

import com.evalengine.dto.PreferenceReviewResponse;
import com.evalengine.dto.SubmitReviewRequest;
import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.PreferenceReview;
import com.evalengine.repository.EvalTaskRepository;
import com.evalengine.repository.PreferenceReviewRepository;
import com.evalengine.repository.UserAccountRepository;
import com.evalengine.security.UserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Applies human preference reviews transactionally with pessimistic locking against duplicate submissions.
 * Maps blind presentation votes back to canonical A/B variants using the server-persisted swap flag.
 */
@Service
public class ReviewService {

    private final EvalTaskRepository tasks;
    private final PreferenceReviewRepository reviews;
    private final UserAccountRepository users;

    public ReviewService(EvalTaskRepository tasks, PreferenceReviewRepository reviews, UserAccountRepository users) {
        this.tasks = tasks;
        this.reviews = reviews;
        this.users = users;
    }

    @Transactional
    public PreferenceReviewResponse submit(long taskId, SubmitReviewRequest request, UserPrincipal principal) {
        var task = tasks.findByIdForReview(taskId).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Evaluation task " + taskId + " was not found."));
        if (!principal.isPrivilegedReviewer()
                && (task.getOwner() == null || !task.getOwner().getId().equals(principal.getId()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have permission to review this evaluation.");
        }
        if (task.getStatus() != EvalTaskStatus.EVALUATED && task.getStatus() != EvalTaskStatus.REVIEWED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only evaluated tasks can receive a review.");
        }

        // Enforce one review per (task, reviewer) while also preventing duplicate single-reviewer overwrites.
        if (reviews.findByEvalTaskId(taskId).isPresent()
                && (task.getOwner() != null && task.getOwner().getId().equals(principal.getId()) || !principal.isPrivilegedReviewer())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A review has already been submitted for this task.");
        }
        boolean alreadyReviewedByUser = reviews.findAllByEvalTaskIdIn(java.util.List.of(taskId)).stream()
                .anyMatch(r -> r.getReviewer() != null && r.getReviewer().getId().equals(principal.getId()));
        if (alreadyReviewedByUser) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You have already submitted a review for this task.");
        }

        boolean wasBlind = task.isBlindReviewEnabled() && Boolean.TRUE.equals(request.presentedBlind());
        boolean swapped = wasBlind && task.isBlindOrderSwapped();
        String canonicalChoice = mapChoice(request.preferredVariant(), swapped);

        var reviewer = users.findById(principal.getId()).orElse(null);
        boolean isAuthor = task.getOwner() != null && task.getOwner().getId().equals(principal.getId());

        var review = new PreferenceReview();
        review.setEvalTask(task);
        review.setReviewer(reviewer);
        review.setPreferredVariant(canonicalChoice);
        review.setReadabilityScore(request.readabilityScore());
        review.setEfficiencyScore(request.efficiencyScore());
        review.setCorrectnessScore(request.correctnessScore());
        review.setMaintainabilityScore(request.maintainabilityScore());
        review.setRationale(request.rationale().trim());
        review.setBlind(wasBlind);
        review.setPresentedOrderSwapped(swapped);
        review.setAuthorReview(isAuthor);
        review.setScoresAJson(swapped ? request.scoresBJson() : request.scoresAJson());
        review.setScoresBJson(swapped ? request.scoresAJson() : request.scoresBJson());

        var savedReview = reviews.save(review);
        task.setStatus(EvalTaskStatus.REVIEWED);
        tasks.save(task);
        return PreferenceReviewResponse.from(savedReview);
    }

    static String mapChoice(String submitted, boolean swapped) {
        if (!swapped) {
            return submitted;
        }
        return switch (submitted) {
            case "A" -> "B";
            case "B" -> "A";
            default -> submitted;
        };
    }
}
