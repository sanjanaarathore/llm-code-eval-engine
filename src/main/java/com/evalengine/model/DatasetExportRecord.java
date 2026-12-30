package com.evalengine.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "dataset_exports")
public class DatasetExportRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exported_by_id")
    private UserAccount exportedBy;

    @Column(nullable = false, length = 24)
    private String format;

    @Column(name = "record_count", nullable = false)
    private int recordCount;

    @Column(name = "warnings_count", nullable = false)
    private int warningsCount;

    @Column(name = "filters_summary", length = 512)
    private String filtersSummary;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public UserAccount getExportedBy() { return exportedBy; }
    public void setExportedBy(UserAccount exportedBy) { this.exportedBy = exportedBy; }
    public String getFormat() { return format; }
    public void setFormat(String format) { this.format = format; }
    public int getRecordCount() { return recordCount; }
    public void setRecordCount(int recordCount) { this.recordCount = recordCount; }
    public int getWarningsCount() { return warningsCount; }
    public void setWarningsCount(int warningsCount) { this.warningsCount = warningsCount; }
    public String getFiltersSummary() { return filtersSummary; }
    public void setFiltersSummary(String filtersSummary) { this.filtersSummary = filtersSummary; }
    public Instant getCreatedAt() { return createdAt; }
}
