package com.evalengine.repository;

import com.evalengine.model.CandidateAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CandidateAttemptRepository extends JpaRepository<CandidateAttempt, Long> {
    List<CandidateAttempt> findAllByEvalTaskIdOrderByAttemptNumberAscRepairAttemptAscVariantLabelAsc(Long evalTaskId);
    List<CandidateAttempt> findAllByEvalTaskIdAndVariantLabelOrderByAttemptNumberAscRepairAttemptAsc(Long evalTaskId, String variantLabel);
}
