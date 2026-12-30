package com.evalengine.repository;

import com.evalengine.model.EvalTestCase;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EvalTestCaseRepository extends JpaRepository<EvalTestCase, Long> {
    List<EvalTestCase> findAllByEvalTaskIdOrderByOrdinalIndexAsc(Long taskId);
}
