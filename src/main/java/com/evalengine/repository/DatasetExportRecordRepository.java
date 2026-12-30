package com.evalengine.repository;

import com.evalengine.model.DatasetExportRecord;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DatasetExportRecordRepository extends JpaRepository<DatasetExportRecord, Long> {

    @EntityGraph(attributePaths = {"exportedBy"})
    List<DatasetExportRecord> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"exportedBy"})
    List<DatasetExportRecord> findAllByExportedByIdOrderByCreatedAtDesc(Long userId, Pageable pageable);
}
