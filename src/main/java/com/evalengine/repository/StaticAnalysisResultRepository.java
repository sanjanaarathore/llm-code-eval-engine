package com.evalengine.repository;

import com.evalengine.model.StaticAnalysisResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StaticAnalysisResultRepository extends JpaRepository<StaticAnalysisResult, Long> {
    List<StaticAnalysisResult> findAllByModelResponseIdOrderByCategoryAscSeverityAscIdAsc(Long modelResponseId);
    List<StaticAnalysisResult> findAllByModelResponseIdIn(List<Long> modelResponseIds);
}
