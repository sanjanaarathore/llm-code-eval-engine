package com.evalengine.repository;

import com.evalengine.model.BenchmarkRun;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BenchmarkRunRepository extends JpaRepository<BenchmarkRun, Long> {
    List<BenchmarkRun> findAllByOrderByCreatedAtDesc(Pageable pageable);
    List<BenchmarkRun> findAllByOwnerIdOrderByCreatedAtDesc(Long ownerId, Pageable pageable);
    List<BenchmarkRun> findAllByStatus(String status);
}
