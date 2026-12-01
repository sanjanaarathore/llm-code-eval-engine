package com.evalengine.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.Instant;

@Entity
public class PreferenceReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "eval_task_id", nullable = false, unique = true)
    private EvalTask evalTask;

    @NotNull
    @Pattern(regexp = "A|B|TIE")
    @Column(nullable = false, length = 3)
    private String preferredVariant;

    @Min(1)
    @Max(5)
    @Column(nullable = false)
    private int readabilityScore;

    @Min(1)
    @Max(5)
    @Column(nullable = false)
    private int efficiencyScore;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String rationale;

    @Column(nullable = false, updatable = false)
    private Instant reviewedAt = Instant.now();

    public Long getId() {
        return id;
    }

    public EvalTask getEvalTask() {
        return evalTask;
    }

    public void setEvalTask(EvalTask evalTask) {
        this.evalTask = evalTask;
    }

    public String getPreferredVariant() {
        return preferredVariant;
    }

    public void setPreferredVariant(String preferredVariant) {
        this.preferredVariant = preferredVariant;
    }

    public int getReadabilityScore() {
        return readabilityScore;
    }

    public void setReadabilityScore(int readabilityScore) {
        this.readabilityScore = readabilityScore;
    }

    public int getEfficiencyScore() {
        return efficiencyScore;
    }

    public void setEfficiencyScore(int efficiencyScore) {
        this.efficiencyScore = efficiencyScore;
    }

    public String getRationale() {
        return rationale;
    }

    public void setRationale(String rationale) {
        this.rationale = rationale;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }
}
