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

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
@Table(name = "eval_task")
public class EvalTask {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private UserAccount owner;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String prompt;

    @Column(name = "class_name", nullable = false, length = 64)
    private String className;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EvalTaskStatus status = EvalTaskStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "execution_mode", nullable = false, length = 16)
    private ExecutionMode executionMode = ExecutionMode.DEMO;

    @Column(name = "problem_id", length = 64)
    private String problemId;

    @Column(name = "model_a", nullable = false, length = 120)
    private String modelA;

    @Column(name = "model_b", nullable = false, length = 120)
    private String modelB;

    @Column(name = "temperature_a", nullable = false)
    private double temperatureA = 0.2;

    @Column(name = "temperature_b", nullable = false)
    private double temperatureB = 0.8;

    @Column(name = "failure_message", columnDefinition = "TEXT")
    private String failureMessage;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount = 1;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(nullable = false, length = 24)
    private String language = "java";

    @Column(name = "comparison_mode", nullable = false, length = 24)
    private String comparisonMode = "strategy";

    @Column(name = "provider_a", nullable = false, length = 48)
    private String providerA = "legacy";

    @Column(name = "provider_b", nullable = false, length = 48)
    private String providerB = "legacy";

    @Column(name = "suite_version", length = 64)
    private String suiteVersion;

    @Column(name = "problem_family", length = 120)
    private String problemFamily;

    @Column(name = "blind_review_enabled", nullable = false)
    private boolean blindReviewEnabled;

    @Column(name = "blind_order_swapped", nullable = false)
    private boolean blindOrderSwapped;

    @Column(name = "strategy_comparison_excluded", nullable = false)
    private boolean strategyComparisonExcluded;

    @Column(name = "duplicate_detected", nullable = false)
    private boolean duplicateDetected;

    @Column(name = "ai_review_enabled", nullable = false)
    private boolean aiReviewEnabled;

    @Column(name = "repair_enabled", nullable = false)
    private boolean repairEnabled;

    @Column(name = "git_commit", length = 64)
    private String gitCommit;

    @Column(name = "hardware_info", length = 255)
    private String hardwareInfo;

    @OneToMany(mappedBy = "evalTask", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordinalIndex ASC")
    private List<EvalTestCase> testCases = new ArrayList<>();

    @OneToMany(mappedBy = "evalTask", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("variantLabel ASC")
    private List<ModelResponse> modelResponses = new ArrayList<>();

    public Long getId() { return id; }
    public UserAccount getOwner() { return owner; }
    public void setOwner(UserAccount owner) { this.owner = owner; }
    public String getPrompt() { return prompt; }
    public void setPrompt(String prompt) { this.prompt = prompt; }
    public String getClassName() { return className; }
    public void setClassName(String className) { this.className = className; }
    public EvalTaskStatus getStatus() { return status; }
    public void setStatus(EvalTaskStatus status) {
        this.status = status;
        this.updatedAt = Instant.now();
    }
    public ExecutionMode getExecutionMode() { return executionMode; }
    public void setExecutionMode(ExecutionMode executionMode) { this.executionMode = executionMode; }
    public String getProblemId() { return problemId; }
    public void setProblemId(String problemId) { this.problemId = problemId; }
    public String getModelA() { return modelA; }
    public void setModelA(String modelA) { this.modelA = modelA; }
    public String getModelB() { return modelB; }
    public void setModelB(String modelB) { this.modelB = modelB; }
    public double getTemperatureA() { return temperatureA; }
    public void setTemperatureA(double temperatureA) { this.temperatureA = temperatureA; }
    public double getTemperatureB() { return temperatureB; }
    public void setTemperatureB(double temperatureB) { this.temperatureB = temperatureB; }
    public String getFailureMessage() { return failureMessage; }
    public void setFailureMessage(String failureMessage) { this.failureMessage = failureMessage; }
    public int getAttemptCount() { return attemptCount; }
    public void setAttemptCount(int attemptCount) { this.attemptCount = attemptCount; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public String getComparisonMode() { return comparisonMode; }
    public void setComparisonMode(String comparisonMode) { this.comparisonMode = comparisonMode; }
    public String getProviderA() { return providerA; }
    public void setProviderA(String providerA) { this.providerA = providerA; }
    public String getProviderB() { return providerB; }
    public void setProviderB(String providerB) { this.providerB = providerB; }
    public String getSuiteVersion() { return suiteVersion; }
    public void setSuiteVersion(String suiteVersion) { this.suiteVersion = suiteVersion; }
    public String getProblemFamily() { return problemFamily; }
    public void setProblemFamily(String problemFamily) { this.problemFamily = problemFamily; }
    public boolean isBlindReviewEnabled() { return blindReviewEnabled; }
    public void setBlindReviewEnabled(boolean blindReviewEnabled) { this.blindReviewEnabled = blindReviewEnabled; }
    public boolean isBlindOrderSwapped() { return blindOrderSwapped; }
    public void setBlindOrderSwapped(boolean blindOrderSwapped) { this.blindOrderSwapped = blindOrderSwapped; }
    public boolean isStrategyComparisonExcluded() { return strategyComparisonExcluded; }
    public void setStrategyComparisonExcluded(boolean strategyComparisonExcluded) { this.strategyComparisonExcluded = strategyComparisonExcluded; }
    public boolean isDuplicateDetected() { return duplicateDetected; }
    public void setDuplicateDetected(boolean duplicateDetected) { this.duplicateDetected = duplicateDetected; }
    public boolean isAiReviewEnabled() { return aiReviewEnabled; }
    public void setAiReviewEnabled(boolean aiReviewEnabled) { this.aiReviewEnabled = aiReviewEnabled; }
    public boolean isRepairEnabled() { return repairEnabled; }
    public void setRepairEnabled(boolean repairEnabled) { this.repairEnabled = repairEnabled; }
    public String getGitCommit() { return gitCommit; }
    public void setGitCommit(String gitCommit) { this.gitCommit = gitCommit; }
    public String getHardwareInfo() { return hardwareInfo; }
    public void setHardwareInfo(String hardwareInfo) { this.hardwareInfo = hardwareInfo; }

    public List<EvalTestCase> getTestCases() {
        return Collections.unmodifiableList(testCases);
    }

    public void addTestCase(EvalTestCase testCase) {
        testCase.setEvalTask(this);
        testCases.add(testCase);
    }

    public List<ModelResponse> getModelResponses() {
        return Collections.unmodifiableList(modelResponses);
    }

    public void addModelResponse(ModelResponse response) {
        response.setEvalTask(this);
        modelResponses.add(response);
    }

    public void clearModelResponses() {
        modelResponses.clear();
    }
}
