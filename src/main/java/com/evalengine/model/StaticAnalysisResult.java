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

/** Defensive static analysis finding or explicit scan status record. */
@Entity
@Table(name = "static_analysis_results")
public class StaticAnalysisResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "model_response_id", nullable = false)
    private ModelResponse modelResponse;

    @Column(name = "tool_name", nullable = false, length = 48)
    private String toolName;

    @Column(name = "tool_version", length = 48)
    private String toolVersion;

    @Column(name = "scan_status", nullable = false, length = 24)
    private String scanStatus;

    @Column(name = "rule_id", length = 120)
    private String ruleId;

    @Column(name = "category", nullable = false, length = 32)
    private String category;

    @Column(name = "severity", length = 24)
    private String severity;

    @Column(name = "confidence", length = 24)
    private String confidence;

    @Column(name = "file_path", length = 255)
    private String filePath;

    @Column(name = "line_number")
    private Integer lineNumber;

    @Column(name = "evidence", columnDefinition = "TEXT")
    private String evidence;

    @Column(name = "remediation", columnDefinition = "TEXT")
    private String remediation;

    @Column(name = "fingerprint", length = 64)
    private String fingerprint;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public ModelResponse getModelResponse() { return modelResponse; }
    public void setModelResponse(ModelResponse modelResponse) { this.modelResponse = modelResponse; }
    public String getToolName() { return toolName; }
    public void setToolName(String toolName) { this.toolName = toolName; }
    public String getToolVersion() { return toolVersion; }
    public void setToolVersion(String toolVersion) { this.toolVersion = toolVersion; }
    public String getScanStatus() { return scanStatus; }
    public void setScanStatus(String scanStatus) { this.scanStatus = scanStatus; }
    public String getRuleId() { return ruleId; }
    public void setRuleId(String ruleId) { this.ruleId = ruleId; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getConfidence() { return confidence; }
    public void setConfidence(String confidence) { this.confidence = confidence; }
    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
    public Integer getLineNumber() { return lineNumber; }
    public void setLineNumber(Integer lineNumber) { this.lineNumber = lineNumber; }
    public String getEvidence() { return evidence; }
    public void setEvidence(String evidence) { this.evidence = evidence; }
    public String getRemediation() { return remediation; }
    public void setRemediation(String remediation) { this.remediation = remediation; }
    public String getFingerprint() { return fingerprint; }
    public void setFingerprint(String fingerprint) { this.fingerprint = fingerprint; }
    public Instant getCreatedAt() { return createdAt; }
}
