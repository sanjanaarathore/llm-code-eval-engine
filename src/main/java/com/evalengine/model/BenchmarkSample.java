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
@Table(name = "benchmark_samples")
public class BenchmarkSample {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "benchmark_run_id", nullable = false)
    private BenchmarkRun benchmarkRun;

    @Column(name = "problem_id", nullable = false, length = 64)
    private String problemId;

    @Column(name = "problem_family", length = 120)
    private String problemFamily;

    @Column(length = 64)
    private String topic;

    @Column(length = 24)
    private String difficulty;

    @Column(nullable = false, length = 24)
    private String language = "java";

    @Column(name = "provider_id", length = 48)
    private String providerId;

    @Column(name = "model_name", nullable = false, length = 120)
    private String modelName;

    @Column(name = "model_digest", length = 128)
    private String modelDigest;

    @Column(name = "sample_index", nullable = false)
    private int sampleIndex;

    @Column(name = "is_repair", nullable = false)
    private boolean repair;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "correctness_status", nullable = false, length = 32)
    private String correctnessStatus;

    @Column(nullable = false)
    private boolean compiled;

    @Column(nullable = false)
    private boolean passed;

    @Column(name = "passed_test_count", nullable = false)
    private int passedTestCount;

    @Column(name = "total_test_count", nullable = false)
    private int totalTestCount;

    @Column(name = "holdout_passed_count", nullable = false)
    private int holdoutPassedCount;

    @Column(name = "holdout_total_count", nullable = false)
    private int holdoutTotalCount;

    @Column(name = "generation_latency_ms", nullable = false)
    private long generationLatencyMs;

    @Column(name = "queue_wait_ms", nullable = false)
    private long queueWaitMs;

    @Column(name = "compilation_time_ms", nullable = false)
    private long compilationTimeMs;

    @Column(name = "execution_time_ms", nullable = false)
    private long executionTimeMs;

    @Column(name = "measured_memory_bytes")
    private Long measuredMemoryBytes;

    @Column(name = "prompt_tokens")
    private Integer promptTokens;

    @Column(name = "completion_tokens")
    private Integer completionTokens;

    @Column(name = "total_tokens")
    private Integer totalTokens;

    @Column(name = "estimated_cost_usd")
    private Double estimatedCostUsd;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "generated_code", columnDefinition = "TEXT")
    private String generatedCode;

    @Column(name = "cold_start")
    private Boolean coldStart;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public BenchmarkRun getBenchmarkRun() { return benchmarkRun; }
    public void setBenchmarkRun(BenchmarkRun benchmarkRun) { this.benchmarkRun = benchmarkRun; }
    public String getProblemId() { return problemId; }
    public void setProblemId(String problemId) { this.problemId = problemId; }
    public String getProblemFamily() { return problemFamily; }
    public void setProblemFamily(String problemFamily) { this.problemFamily = problemFamily; }
    public String getTopic() { return topic; }
    public void setTopic(String topic) { this.topic = topic; }
    public String getDifficulty() { return difficulty; }
    public void setDifficulty(String difficulty) { this.difficulty = difficulty; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public String getProviderId() { return providerId; }
    public void setProviderId(String providerId) { this.providerId = providerId; }
    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }
    public String getModelDigest() { return modelDigest; }
    public void setModelDigest(String modelDigest) { this.modelDigest = modelDigest; }
    public int getSampleIndex() { return sampleIndex; }
    public void setSampleIndex(int sampleIndex) { this.sampleIndex = sampleIndex; }
    public boolean isRepair() { return repair; }
    public void setRepair(boolean repair) { this.repair = repair; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getCorrectnessStatus() { return correctnessStatus; }
    public void setCorrectnessStatus(String correctnessStatus) { this.correctnessStatus = correctnessStatus; }
    public boolean isCompiled() { return compiled; }
    public void setCompiled(boolean compiled) { this.compiled = compiled; }
    public boolean isPassed() { return passed; }
    public void setPassed(boolean passed) { this.passed = passed; }
    public int getPassedTestCount() { return passedTestCount; }
    public void setPassedTestCount(int passedTestCount) { this.passedTestCount = passedTestCount; }
    public int getTotalTestCount() { return totalTestCount; }
    public void setTotalTestCount(int totalTestCount) { this.totalTestCount = totalTestCount; }
    public int getHoldoutPassedCount() { return holdoutPassedCount; }
    public void setHoldoutPassedCount(int holdoutPassedCount) { this.holdoutPassedCount = holdoutPassedCount; }
    public int getHoldoutTotalCount() { return holdoutTotalCount; }
    public void setHoldoutTotalCount(int holdoutTotalCount) { this.holdoutTotalCount = holdoutTotalCount; }
    public long getGenerationLatencyMs() { return generationLatencyMs; }
    public void setGenerationLatencyMs(long generationLatencyMs) { this.generationLatencyMs = generationLatencyMs; }
    public long getQueueWaitMs() { return queueWaitMs; }
    public void setQueueWaitMs(long queueWaitMs) { this.queueWaitMs = queueWaitMs; }
    public long getCompilationTimeMs() { return compilationTimeMs; }
    public void setCompilationTimeMs(long compilationTimeMs) { this.compilationTimeMs = compilationTimeMs; }
    public long getExecutionTimeMs() { return executionTimeMs; }
    public void setExecutionTimeMs(long executionTimeMs) { this.executionTimeMs = executionTimeMs; }
    public Long getMeasuredMemoryBytes() { return measuredMemoryBytes; }
    public void setMeasuredMemoryBytes(Long measuredMemoryBytes) { this.measuredMemoryBytes = measuredMemoryBytes; }
    public Integer getPromptTokens() { return promptTokens; }
    public void setPromptTokens(Integer promptTokens) { this.promptTokens = promptTokens; }
    public Integer getCompletionTokens() { return completionTokens; }
    public void setCompletionTokens(Integer completionTokens) { this.completionTokens = completionTokens; }
    public Integer getTotalTokens() { return totalTokens; }
    public void setTotalTokens(Integer totalTokens) { this.totalTokens = totalTokens; }
    public Double getEstimatedCostUsd() { return estimatedCostUsd; }
    public void setEstimatedCostUsd(Double estimatedCostUsd) { this.estimatedCostUsd = estimatedCostUsd; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public String getGeneratedCode() { return generatedCode; }
    public void setGeneratedCode(String generatedCode) { this.generatedCode = generatedCode; }
    public Boolean getColdStart() { return coldStart; }
    public void setColdStart(Boolean coldStart) { this.coldStart = coldStart; }
    public Instant getCreatedAt() { return createdAt; }
}
