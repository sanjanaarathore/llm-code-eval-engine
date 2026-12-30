package com.evalengine.repository;

import com.evalengine.model.EvalTask;
import com.evalengine.model.EvalTaskStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EvalTaskRepository extends JpaRepository<EvalTask, Long>, JpaSpecificationExecutor<EvalTask> {

    @EntityGraph(attributePaths = {"owner", "modelResponses"})
    Optional<EvalTask> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"owner"})
    List<EvalTask> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"owner"})
    List<EvalTask> findAllByOwnerIdOrderByCreatedAtDesc(Long ownerId, Pageable pageable);

    @EntityGraph(attributePaths = {"owner", "modelResponses"})
    List<EvalTask> findAllByStatusIn(Collection<EvalTaskStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select task from EvalTask task where task.id = :id")
    Optional<EvalTask> findByIdForReview(@Param("id") long id);

    List<EvalTask> findByStatusOrderByCreatedAtAsc(EvalTaskStatus status, Pageable pageable);

    List<EvalTask> findByOwnerIdAndStatusOrderByCreatedAtAsc(Long ownerId, EvalTaskStatus status, Pageable pageable);

    long countByStatusIn(Collection<EvalTaskStatus> statuses);

    long countByOwnerId(Long ownerId);

    long countByOwnerIdAndStatusIn(Long ownerId, Collection<EvalTaskStatus> statuses);

    @Query("select task.id from EvalTask task where task.owner.id = :ownerId order by task.createdAt desc")
    List<Long> findIdsByOwnerId(@Param("ownerId") Long ownerId, Pageable pageable);
}
