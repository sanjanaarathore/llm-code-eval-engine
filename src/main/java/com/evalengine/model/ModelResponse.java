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

    public List<TestCaseResult> getTestResults() {
        return Collections.unmodifiableList(testResults);
    }

    public void addTestResult(TestCaseResult result) {
        result.setModelResponse(this);
        testResults.add(result);
    }
}
