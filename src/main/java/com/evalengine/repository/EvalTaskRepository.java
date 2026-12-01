package com.evalengine.repository;

import com.evalengine.model.EvalTask;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EvalTaskRepository extends JpaRepository<EvalTask, Long> {

    @Override
    @EntityGraph(attributePaths = "modelResponses")
    Optional<EvalTask> findById(Long id);

    @EntityGraph(attributePaths = "modelResponses")
    List<EvalTask> findAllByOrderByIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select task from EvalTask task where task.id = :id")
    Optional<EvalTask> findByIdForReview(@Param("id") long id);
}
