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

/** Optional AI judge review — kept strictly separate from deterministic tests and human reviews. */
@Entity
@Table(name = "ai_reviews")
public class AiReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "eval_task_id", nullable = false)
    private EvalTask evalTask;

    @Column(name = "judge_provider", nullable = false, length = 48)
    private String judgeProvider;

    @Column(name = "judge_model", nullable = false, length = 120)
    private String judgeModel;

    @Column(name = "self_evaluation_warning", nullable = false)
    private boolean selfEvaluationWarning;

    @Column(name = "preferred_variant", nullable = false, length = 32)
    private String preferredVariant;

    @Column(name = "uncertainty", length = 24)
    private String uncertainty;

    @Column(name = "readability_a")
    private Integer readabilityA;
    @Column(name = "maintainability_a")
    private Integer maintainabilityA;
    @Column(name = "efficiency_a")
    private Integer efficiencyA;
    @Column(name = "correctness_a")
    private Integer correctnessA;

    @Column(name = "readability_b")
    private Integer readabilityB;
    @Column(name = "maintainability_b")
    private Integer maintainabilityB;
    @Column(name = "efficiency_b")
    private Integer efficiencyB;
    @Column(name = "correctness_b")
    private Integer correctnessB;

    @Column(name = "summary_json", columnDefinition = "TEXT")
    private String summaryJson;

    @Column(name = "raw_response", columnDefinition = "TEXT")
    private String rawResponse;

    @Column(name = "latency_ms", nullable = false)
    private long latencyMs;

    @Column(name = "prompt_tokens")
    private Integer promptTokens;

    @Column(name = "completion_tokens")
    private Integer completionTokens;

    @Column(name = "total_tokens")
    private Integer totalTokens;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public EvalTask getEvalTask() { return evalTask; }
    public void setEvalTask(EvalTask evalTask) { this.evalTask = evalTask; }
    public String getJudgeProvider() { return judgeProvider; }
    public void setJudgeProvider(String judgeProvider) { this.judgeProvider = judgeProvider; }
    public String getJudgeModel() { return judgeModel; }
    public void setJudgeModel(String judgeModel) { this.judgeModel = judgeModel; }
    public boolean isSelfEvaluationWarning() { return selfEvaluationWarning; }
    public void setSelfEvaluationWarning(boolean selfEvaluationWarning) { this.selfEvaluationWarning = selfEvaluationWarning; }
    public String getPreferredVariant() { return preferredVariant; }
    public void setPreferredVariant(String preferredVariant) { this.preferredVariant = preferredVariant; }
    public String getUncertainty() { return uncertainty; }
    public void setUncertainty(String uncertainty) { this.uncertainty = uncertainty; }
    public Integer getReadabilityA() { return readabilityA; }
    public void setReadabilityA(Integer readabilityA) { this.readabilityA = readabilityA; }
    public Integer getMaintainabilityA() { return maintainabilityA; }
    public void setMaintainabilityA(Integer maintainabilityA) { this.maintainabilityA = maintainabilityA; }
    public Integer getEfficiencyA() { return efficiencyA; }
    public void setEfficiencyA(Integer efficiencyA) { this.efficiencyA = efficiencyA; }
    public Integer getCorrectnessA() { return correctnessA; }
    public void setCorrectnessA(Integer correctnessA) { this.correctnessA = correctnessA; }
    public Integer getReadabilityB() { return readabilityB; }
    public void setReadabilityB(Integer readabilityB) { this.readabilityB = readabilityB; }
    public Integer getMaintainabilityB() { return maintainabilityB; }
    public void setMaintainabilityB(Integer maintainabilityB) { this.maintainabilityB = maintainabilityB; }
    public Integer getEfficiencyB() { return efficiencyB; }
    public void setEfficiencyB(Integer efficiencyB) { this.efficiencyB = efficiencyB; }
    public Integer getCorrectnessB() { return correctnessB; }
    public void setCorrectnessB(Integer correctnessB) { this.correctnessB = correctnessB; }
    public String getSummaryJson() { return summaryJson; }
    public void setSummaryJson(String summaryJson) { this.summaryJson = summaryJson; }
    public String getRawResponse() { return rawResponse; }
    public void setRawResponse(String rawResponse) { this.rawResponse = rawResponse; }
    public long getLatencyMs() { return latencyMs; }
    public void setLatencyMs(long latencyMs) { this.latencyMs = latencyMs; }
    public Integer getPromptTokens() { return promptTokens; }
    public void setPromptTokens(Integer promptTokens) { this.promptTokens = promptTokens; }
    public Integer getCompletionTokens() { return completionTokens; }
    public void setCompletionTokens(Integer completionTokens) { this.completionTokens = completionTokens; }
    public Integer getTotalTokens() { return totalTokens; }
    public void setTotalTokens(Integer totalTokens) { this.totalTokens = totalTokens; }
    public Instant getCreatedAt() { return createdAt; }
}
