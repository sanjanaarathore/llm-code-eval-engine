package com.evalengine.model;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
@Table(
        name = "model_response",
        uniqueConstraints = @UniqueConstraint(columnNames = {"eval_task_id", "variant_label"})
)
public class ModelResponse {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "eval_task_id", nullable = false)
    private EvalTask evalTask;

    @Column(name = "variant_label", nullable = false, length = 1)
    private String variantLabel;

    @Column(name = "model_name", nullable = false, length = 120)
    private String modelName;

    @Column(nullable = false)
    private double temperature = 0.2;

    @Column(name = "generated_code", columnDefinition = "TEXT")
    private String generatedCode;

    @Column(nullable = false)
    private boolean compiled;

    @Column(name = "execution_succeeded", nullable = false)
    private boolean executionSucceeded;

    @Column(nullable = false)
    private boolean passed;

    @Enumerated(EnumType.STRING)
    @Column(name = "correctness_status", nullable = false, length = 32)
    private CorrectnessStatus correctnessStatus = CorrectnessStatus.UNVERIFIED;

    @Column(columnDefinition = "TEXT")
    private String stdout;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "compilation_time_ms", nullable = false)
    private long compilationTimeMs;

    @Column(name = "execution_time_ms", nullable = false)
    private long executionTimeMs;

    @Column(name = "generation_latency_ms", nullable = false)
    private long generationLatencyMs;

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

    @Column(name = "demo_mode", nullable = false)
    private boolean demoMode = true;

    @Column(name = "provider_id", length = 48)
    private String providerId;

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

    @Column(name = "normalized_code_hash", length = 64)
    private String normalizedCodeHash;

    @Column(name = "is_duplicate", nullable = false)
    private boolean duplicate;

    @Column(name = "candidate_status", nullable = false, length = 32)
    private String candidateStatus = "COMPLETED";

    @Column(name = "execution_state", nullable = false, length = 24)
    private String executionState = "EXECUTED";

    @Column(name = "attempt_number", nullable = false)
    private int attemptNumber = 1;

    @Column(name = "repair_attempt", nullable = false)
    private int repairAttempt;

    @Column(name = "measured_memory_bytes")
    private Long measuredMemoryBytes;

    @Column(name = "memory_measurement_method", length = 64)
    private String memoryMeasurementMethod;

    @Column(name = "cold_start")
    private Boolean coldStart;

    @OneToMany(mappedBy = "modelResponse", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordinalIndex ASC")
    private List<TestCaseResult> testResults = new ArrayList<>();

    public Long getId() { return id; }
    public EvalTask getEvalTask() { return evalTask; }
    public void setEvalTask(EvalTask evalTask) { this.evalTask = evalTask; }
    public String getVariantLabel() { return variantLabel; }
    public void setVariantLabel(String variantLabel) { this.variantLabel = variantLabel; }
    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }
    public double getTemperature() { return temperature; }
    public void setTemperature(double temperature) { this.temperature = temperature; }
    public String getGeneratedCode() { return generatedCode; }
    public void setGeneratedCode(String generatedCode) { this.generatedCode = generatedCode; }
    public boolean isCompiled() { return compiled; }
    public void setCompiled(boolean compiled) { this.compiled = compiled; }
    public boolean isExecutionSucceeded() { return executionSucceeded; }
    public void setExecutionSucceeded(boolean executionSucceeded) { this.executionSucceeded = executionSucceeded; }
    public boolean isPassed() { return passed; }
    public void setPassed(boolean passed) { this.passed = passed; }
    public CorrectnessStatus getCorrectnessStatus() { return correctnessStatus; }
    public void setCorrectnessStatus(CorrectnessStatus correctnessStatus) { this.correctnessStatus = correctnessStatus; }
    public String getStdout() { return stdout; }
    public void setStdout(String stdout) { this.stdout = stdout; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public long getCompilationTimeMs() { return compilationTimeMs; }
    public void setCompilationTimeMs(long compilationTimeMs) { this.compilationTimeMs = compilationTimeMs; }
    public long getExecutionTimeMs() { return executionTimeMs; }
    public void setExecutionTimeMs(long executionTimeMs) { this.executionTimeMs = executionTimeMs; }
    public long getGenerationLatencyMs() { return generationLatencyMs; }
    public void setGenerationLatencyMs(long generationLatencyMs) { this.generationLatencyMs = generationLatencyMs; }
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
    public boolean isDemoMode() { return demoMode; }
    public void setDemoMode(boolean demoMode) { this.demoMode = demoMode; }
    public String getProviderId() { return providerId; }
    public void setProviderId(String providerId) { this.providerId = providerId; }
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
    public String getNormalizedCodeHash() { return normalizedCodeHash; }
    public void setNormalizedCodeHash(String normalizedCodeHash) { this.normalizedCodeHash = normalizedCodeHash; }
    public boolean isDuplicate() { return duplicate; }
    public void setDuplicate(boolean duplicate) { this.duplicate = duplicate; }
    public String getCandidateStatus() { return candidateStatus; }
    public void setCandidateStatus(String candidateStatus) { this.candidateStatus = candidateStatus; }
    public String getExecutionState() { return executionState; }
    public void setExecutionState(String executionState) { this.executionState = executionState; }
    public int getAttemptNumber() { return attemptNumber; }
    public void setAttemptNumber(int attemptNumber) { this.attemptNumber = attemptNumber; }
    public int getRepairAttempt() { return repairAttempt; }
    public void setRepairAttempt(int repairAttempt) { this.repairAttempt = repairAttempt; }
    public Long getMeasuredMemoryBytes() { return measuredMemoryBytes; }
    public void setMeasuredMemoryBytes(Long measuredMemoryBytes) { this.measuredMemoryBytes = measuredMemoryBytes; }
    public String getMemoryMeasurementMethod() { return memoryMeasurementMethod; }
    public void setMemoryMeasurementMethod(String memoryMeasurementMethod) { this.memoryMeasurementMethod = memoryMeasurementMethod; }
    public Boolean getColdStart() { return coldStart; }
    public void setColdStart(Boolean coldStart) { this.coldStart = coldStart; }

    public List<TestCaseResult> getTestResults() {
        return Collections.unmodifiableList(testResults);
    }

    public void addTestResult(TestCaseResult result) {
        result.setModelResponse(this);
        testResults.add(result);
    }
}
