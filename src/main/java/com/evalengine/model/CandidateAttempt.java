package com.evalengine.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/** Immutable record of every candidate generation/retry/repair attempt. */
@Entity
@Table(name = "candidate_attempts")
public class CandidateAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "eval_task_id", nullable = false)
    private EvalTask evalTask;

    @Column(name = "variant_label", nullable = false, length = 1)
    private String variantLabel;

    @Column(name = "attempt_number", nullable = false)
    private int attemptNumber = 1;

    @Column(name = "repair_attempt", nullable = false)
    private int repairAttempt;

    @Column(name = "is_repair", nullable = false)
    private boolean repair;

    @Column(name = "provider_id", length = 48)
    private String providerId;

    @Column(name = "model_name", nullable = false, length = 120)
    private String modelName;

    @Column(name = "returned_model", length = 160)
    private String returnedModel;

    @Column(name = "model_digest", length = 128)
    private String modelDigest;

    @Column(name = "strategy_label", length = 32)
    private String strategyLabel;

    @Column(name = "prompt_template_version", length = 64)
    private String promptTemplateVersion;

    @Column(name = "request_id", length = 128)
    private String requestId;

    @Column(name = "finish_reason", length = 64)
    private String finishReason;

    @Column(name = "raw_response", columnDefinition = "TEXT")
    private String rawResponse;

    @Column(name = "extracted_code", columnDefinition = "TEXT")
    private String extractedCode;

    @Column(name = "source_diff", columnDefinition = "TEXT")
    private String sourceDiff;

    @Column(name = "candidate_status", nullable = false, length = 32)
    private String candidateStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "correctness_status", nullable = false, length = 32)
    private CorrectnessStatus correctnessStatus = CorrectnessStatus.UNVERIFIED;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "generation_latency_ms", nullable = false)
    private long generationLatencyMs;

    @Column(name = "compilation_time_ms", nullable = false)
    private long compilationTimeMs;

    @Column(name = "execution_time_ms", nullable = false)
    private long executionTimeMs;

    @Column(name = "prompt_tokens")
    private Integer promptTokens;

    @Column(name = "completion_tokens")
    private Integer completionTokens;

    @Column(name = "total_tokens")
    private Integer totalTokens;

    @Column(name = "passed_test_count", nullable = false)
    private int passedTestCount;

    @Column(name = "total_test_count", nullable = false)
    private int totalTestCount;

    @Column(name = "holdout_passed_count", nullable = false)
    private int holdoutPassedCount;

    @Column(name = "holdout_total_count", nullable = false)
    private int holdoutTotalCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public EvalTask getEvalTask() { return evalTask; }
    public void setEvalTask(EvalTask evalTask) { this.evalTask = evalTask; }
    public String getVariantLabel() { return variantLabel; }
    public void setVariantLabel(String variantLabel) { this.variantLabel = variantLabel; }
    public int getAttemptNumber() { return attemptNumber; }
    public void setAttemptNumber(int attemptNumber) { this.attemptNumber = attemptNumber; }
    public int getRepairAttempt() { return repairAttempt; }
    public void setRepairAttempt(int repairAttempt) { this.repairAttempt = repairAttempt; }
    public boolean isRepair() { return repair; }
    public void setRepair(boolean repair) { this.repair = repair; }
    public String getProviderId() { return providerId; }
    public void setProviderId(String providerId) { this.providerId = providerId; }
    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }
    public String getReturnedModel() { return returnedModel; }
    public void setReturnedModel(String returnedModel) { this.returnedModel = returnedModel; }
    public String getModelDigest() { return modelDigest; }
    public void setModelDigest(String modelDigest) { this.modelDigest = modelDigest; }
    public String getStrategyLabel() { return strategyLabel; }
    public void setStrategyLabel(String strategyLabel) { this.strategyLabel = strategyLabel; }
    public String getPromptTemplateVersion() { return promptTemplateVersion; }
    public void setPromptTemplateVersion(String promptTemplateVersion) { this.promptTemplateVersion = promptTemplateVersion; }
    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }
    public String getFinishReason() { return finishReason; }
    public void setFinishReason(String finishReason) { this.finishReason = finishReason; }
    public String getRawResponse() { return rawResponse; }
    public void setRawResponse(String rawResponse) { this.rawResponse = rawResponse; }
    public String getExtractedCode() { return extractedCode; }
    public void setExtractedCode(String extractedCode) { this.extractedCode = extractedCode; }
    public String getSourceDiff() { return sourceDiff; }
    public void setSourceDiff(String sourceDiff) { this.sourceDiff = sourceDiff; }
    public String getCandidateStatus() { return candidateStatus; }
    public void setCandidateStatus(String candidateStatus) { this.candidateStatus = candidateStatus; }
    public CorrectnessStatus getCorrectnessStatus() { return correctnessStatus; }
    public void setCorrectnessStatus(CorrectnessStatus correctnessStatus) { this.correctnessStatus = correctnessStatus; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public long getGenerationLatencyMs() { return generationLatencyMs; }
    public void setGenerationLatencyMs(long generationLatencyMs) { this.generationLatencyMs = generationLatencyMs; }
    public long getCompilationTimeMs() { return compilationTimeMs; }
    public void setCompilationTimeMs(long compilationTimeMs) { this.compilationTimeMs = compilationTimeMs; }
    public long getExecutionTimeMs() { return executionTimeMs; }
    public void setExecutionTimeMs(long executionTimeMs) { this.executionTimeMs = executionTimeMs; }
    public Integer getPromptTokens() { return promptTokens; }
    public void setPromptTokens(Integer promptTokens) { this.promptTokens = promptTokens; }
    public Integer getCompletionTokens() { return completionTokens; }
    public void setCompletionTokens(Integer completionTokens) { this.completionTokens = completionTokens; }
    public Integer getTotalTokens() { return totalTokens; }
    public void setTotalTokens(Integer totalTokens) { this.totalTokens = totalTokens; }
    public int getPassedTestCount() { return passedTestCount; }
    public void setPassedTestCount(int passedTestCount) { this.passedTestCount = passedTestCount; }
    public int getTotalTestCount() { return totalTestCount; }
    public void setTotalTestCount(int totalTestCount) { this.totalTestCount = totalTestCount; }
    public int getHoldoutPassedCount() { return holdoutPassedCount; }
    public void setHoldoutPassedCount(int holdoutPassedCount) { this.holdoutPassedCount = holdoutPassedCount; }
    public int getHoldoutTotalCount() { return holdoutTotalCount; }
    public void setHoldoutTotalCount(int holdoutTotalCount) { this.holdoutTotalCount = holdoutTotalCount; }
    public Instant getCreatedAt() { return createdAt; }
}
