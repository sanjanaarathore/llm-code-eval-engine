package com.evalengine.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "preference_review")
public class PreferenceReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "eval_task_id", nullable = false)
    private EvalTask evalTask;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewer_id")
    private UserAccount reviewer;

    @Column(name = "preferred_variant", nullable = false, length = 16)
    private String preferredVariant;

    @Column(name = "readability_score", nullable = false)
    private int readabilityScore;

    @Column(name = "efficiency_score", nullable = false)
    private int efficiencyScore;

    @Column(name = "correctness_score", nullable = false)
    private int correctnessScore;

    @Column(name = "maintainability_score", nullable = false)
    private int maintainabilityScore;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String rationale;

    @Column(name = "is_blind", nullable = false)
    private boolean blind;

    @Column(name = "presented_order_swapped", nullable = false)
    private boolean presentedOrderSwapped;

    @Column(name = "is_author_review", nullable = false)
    private boolean authorReview;

    @Column(name = "scores_a_json", columnDefinition = "TEXT")
    private String scoresAJson;

    @Column(name = "scores_b_json", columnDefinition = "TEXT")
    private String scoresBJson;

    @Column(name = "reviewed_at", nullable = false, updatable = false)
    private Instant reviewedAt = Instant.now();

    public Long getId() { return id; }
    public EvalTask getEvalTask() { return evalTask; }
    public void setEvalTask(EvalTask evalTask) { this.evalTask = evalTask; }
    public UserAccount getReviewer() { return reviewer; }
    public void setReviewer(UserAccount reviewer) { this.reviewer = reviewer; }
    public String getPreferredVariant() { return preferredVariant; }
    public void setPreferredVariant(String preferredVariant) { this.preferredVariant = preferredVariant; }
    public int getReadabilityScore() { return readabilityScore; }
    public void setReadabilityScore(int readabilityScore) { this.readabilityScore = readabilityScore; }
    public int getEfficiencyScore() { return efficiencyScore; }
    public void setEfficiencyScore(int efficiencyScore) { this.efficiencyScore = efficiencyScore; }
    public int getCorrectnessScore() { return correctnessScore; }
    public void setCorrectnessScore(int correctnessScore) { this.correctnessScore = correctnessScore; }
    public int getMaintainabilityScore() { return maintainabilityScore; }
    public void setMaintainabilityScore(int maintainabilityScore) { this.maintainabilityScore = maintainabilityScore; }
    public String getRationale() { return rationale; }
    public void setRationale(String rationale) { this.rationale = rationale; }
    public boolean isBlind() { return blind; }
    public void setBlind(boolean blind) { this.blind = blind; }
    public boolean isPresentedOrderSwapped() { return presentedOrderSwapped; }
    public void setPresentedOrderSwapped(boolean presentedOrderSwapped) { this.presentedOrderSwapped = presentedOrderSwapped; }
    public boolean isAuthorReview() { return authorReview; }
    public void setAuthorReview(boolean authorReview) { this.authorReview = authorReview; }
    public String getScoresAJson() { return scoresAJson; }
    public void setScoresAJson(String scoresAJson) { this.scoresAJson = scoresAJson; }
    public String getScoresBJson() { return scoresBJson; }
    public void setScoresBJson(String scoresBJson) { this.scoresBJson = scoresBJson; }
    public Instant getReviewedAt() { return reviewedAt; }
}
