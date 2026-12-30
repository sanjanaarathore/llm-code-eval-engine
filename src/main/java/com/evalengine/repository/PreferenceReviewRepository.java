package com.evalengine.repository;

import com.evalengine.model.PreferenceReview;
import com.evalengine.model.EvalTaskStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PreferenceReviewRepository extends JpaRepository<PreferenceReview, Long> {

    @EntityGraph(attributePaths = {"reviewer"})
    Optional<PreferenceReview> findByEvalTaskId(long taskId);

    @EntityGraph(attributePaths = {"reviewer"})
    List<PreferenceReview> findAllByEvalTaskIdIn(Collection<Long> taskIds);

    @EntityGraph(attributePaths = {"evalTask", "evalTask.owner", "evalTask.modelResponses", "reviewer"})
    List<PreferenceReview> findAllByEvalTaskStatusAndPreferredVariantNotOrderByIdAsc(
            EvalTaskStatus status, String excludedVariant);

    @EntityGraph(attributePaths = {"evalTask", "evalTask.owner", "reviewer"})
    Page<PreferenceReview> findAllByEvalTaskStatusOrderByIdAsc(EvalTaskStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"evalTask", "evalTask.owner", "reviewer"})
    Page<PreferenceReview> findAllByEvalTaskStatusAndEvalTaskOwnerIdOrderByIdAsc(
            EvalTaskStatus status, Long ownerId, Pageable pageable);
}
