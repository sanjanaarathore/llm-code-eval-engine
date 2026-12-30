package com.evalengine.repository;

import com.evalengine.model.AiReview;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AiReviewRepository extends JpaRepository<AiReview, Long> {
    Optional<AiReview> findTopByEvalTaskIdOrderByCreatedAtDesc(Long evalTaskId);
    List<AiReview> findAllByEvalTaskIdOrderByCreatedAtDesc(Long evalTaskId);
}
