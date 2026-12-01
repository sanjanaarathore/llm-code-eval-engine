package com.evalengine.repository;

import com.evalengine.model.EvalTaskStatus;
import com.evalengine.model.PreferenceReview;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PreferenceReviewRepository extends JpaRepository<PreferenceReview, Long> {

    Optional<PreferenceReview> findByEvalTaskId(long taskId);

    List<PreferenceReview> findAllByEvalTaskIdIn(Collection<Long> taskIds);

    @EntityGraph(attributePaths = {"evalTask", "evalTask.modelResponses"})
    List<PreferenceReview> findAllByEvalTaskStatusAndPreferredVariantNotOrderByIdAsc(
            EvalTaskStatus status, String excludedVariant);
}
