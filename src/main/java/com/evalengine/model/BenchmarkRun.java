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
@Table(name = "benchmark_runs")
public class BenchmarkRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private UserAccount owner;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(name = "suite_id", nullable = false, length = 64)
    private String suiteId;

    @Column(name = "suite_version", nullable = false, length = 64)
    private String suiteVersion;

    @Column(nullable = false, length = 24)
    private String language = "java";

    @Column(nullable = false, length = 24)
    private String status = "PENDING";

    @Column(name = "models_json", nullable = false, columnDefinition = "TEXT")
    private String modelsJson;

    @Column(name = "samples_per_problem", nullable = false)
    private int samplesPerProblem = 1;

    @Column(nullable = false)
    private double temperature = 0.2;

    @Column(name = "max_output_tokens", nullable = false)
    private int maxOutputTokens = 1536;

    @Column(name = "total_jobs", nullable = false)
    private int totalJobs;

    @Column(name = "completed_jobs", nullable = false)
    private int completedJobs;

    @Column(name = "failed_jobs", nullable = false)
    private int failedJobs;

    @Column(name = "infra_error_jobs", nullable = false)
    private int infraErrorJobs;

    @Column(name = "prompt_template_version", length = 64)
    private String promptTemplateVersion;

    @Column(name = "git_commit", length = 64)
    private String gitCommit;

    @Column(name = "hardware_info", length = 255)
    private String hardwareInfo;

    @Column(name = "runtime_image", length = 160)
    private String runtimeImage;

    @Column(name = "estimated_cost_usd")
    private Double estimatedCostUsd;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(name = "completed_at")
    private Instant completedAt;

    public Long getId() { return id; }
    public UserAccount getOwner() { return owner; }
    public void setOwner(UserAccount owner) { this.owner = owner; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSuiteId() { return suiteId; }
    public void setSuiteId(String suiteId) { this.suiteId = suiteId; }
    public String getSuiteVersion() { return suiteVersion; }
    public void setSuiteVersion(String suiteVersion) { this.suiteVersion = suiteVersion; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; this.updatedAt = Instant.now(); }
    public String getModelsJson() { return modelsJson; }
    public void setModelsJson(String modelsJson) { this.modelsJson = modelsJson; }
    public int getSamplesPerProblem() { return samplesPerProblem; }
    public void setSamplesPerProblem(int samplesPerProblem) { this.samplesPerProblem = samplesPerProblem; }
    public double getTemperature() { return temperature; }
    public void setTemperature(double temperature) { this.temperature = temperature; }
    public int getMaxOutputTokens() { return maxOutputTokens; }
    public void setMaxOutputTokens(int maxOutputTokens) { this.maxOutputTokens = maxOutputTokens; }
    public int getTotalJobs() { return totalJobs; }
    public void setTotalJobs(int totalJobs) { this.totalJobs = totalJobs; }
    public int getCompletedJobs() { return completedJobs; }
    public void setCompletedJobs(int completedJobs) { this.completedJobs = completedJobs; }
    public int getFailedJobs() { return failedJobs; }
    public void setFailedJobs(int failedJobs) { this.failedJobs = failedJobs; }
    public int getInfraErrorJobs() { return infraErrorJobs; }
    public void setInfraErrorJobs(int infraErrorJobs) { this.infraErrorJobs = infraErrorJobs; }
    public String getPromptTemplateVersion() { return promptTemplateVersion; }
    public void setPromptTemplateVersion(String promptTemplateVersion) { this.promptTemplateVersion = promptTemplateVersion; }
    public String getGitCommit() { return gitCommit; }
    public void setGitCommit(String gitCommit) { this.gitCommit = gitCommit; }
    public String getHardwareInfo() { return hardwareInfo; }
    public void setHardwareInfo(String hardwareInfo) { this.hardwareInfo = hardwareInfo; }
    public String getRuntimeImage() { return runtimeImage; }
    public void setRuntimeImage(String runtimeImage) { this.runtimeImage = runtimeImage; }
    public Double getEstimatedCostUsd() { return estimatedCostUsd; }
    public void setEstimatedCostUsd(Double estimatedCostUsd) { this.estimatedCostUsd = estimatedCostUsd; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
