package com.evalengine.repository;

import com.evalengine.model.BenchmarkSample;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BenchmarkSampleRepository extends JpaRepository<BenchmarkSample, Long> {
    List<BenchmarkSample> findAllByBenchmarkRunIdOrderByIdAsc(Long benchmarkRunId);
    List<BenchmarkSample> findAllByBenchmarkRunIdAndRepairFalse(Long benchmarkRunId);
}
