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
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
        name = "eval_test_cases",
        uniqueConstraints = @UniqueConstraint(columnNames = {"eval_task_id", "ordinal_index"})
)
public class EvalTestCase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "eval_task_id", nullable = false)
    private EvalTask evalTask;

    @Column(name = "ordinal_index", nullable = false)
    private int ordinalIndex;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String stdin = "";

    @Column(name = "expected_output", nullable = false, columnDefinition = "TEXT")
    private String expectedOutput = "";

    @Column(nullable = false, length = 48)
    private String category = "standard";

    @Column(nullable = false, length = 16)
    private String visibility = "VISIBLE";

    @Column(nullable = false, length = 32)
    private String source = "USER";

    @Column(nullable = false)
    private boolean verified = true;

    @Column(name = "comparison_mode", nullable = false, length = 24)
    private String comparisonMode = "NORMALIZED";

    @Column(name = "numeric_tolerance")
    private Double numericTolerance;

    public Long getId() { return id; }
    public EvalTask getEvalTask() { return evalTask; }
    public void setEvalTask(EvalTask evalTask) { this.evalTask = evalTask; }
    public int getOrdinalIndex() { return ordinalIndex; }
    public void setOrdinalIndex(int ordinalIndex) { this.ordinalIndex = ordinalIndex; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getStdin() { return stdin; }
    public void setStdin(String stdin) { this.stdin = stdin; }
    public String getExpectedOutput() { return expectedOutput; }
    public void setExpectedOutput(String expectedOutput) { this.expectedOutput = expectedOutput; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getVisibility() { return visibility; }
    public void setVisibility(String visibility) { this.visibility = visibility; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public boolean isVerified() { return verified; }
    public void setVerified(boolean verified) { this.verified = verified; }
    public String getComparisonMode() { return comparisonMode; }
    public void setComparisonMode(String comparisonMode) { this.comparisonMode = comparisonMode; }
    public Double getNumericTolerance() { return numericTolerance; }
    public void setNumericTolerance(Double numericTolerance) { this.numericTolerance = numericTolerance; }
}
