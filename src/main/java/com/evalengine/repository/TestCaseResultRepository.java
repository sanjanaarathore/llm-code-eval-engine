package com.evalengine.repository;

import com.evalengine.model.TestCaseResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TestCaseResultRepository extends JpaRepository<TestCaseResult, Long> {
    List<TestCaseResult> findAllByModelResponseIdOrderByOrdinalIndexAsc(Long modelResponseId);
}
