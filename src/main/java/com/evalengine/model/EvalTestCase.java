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
}
