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
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
        name = "test_case_results",
        uniqueConstraints = @UniqueConstraint(columnNames = {"model_response_id", "ordinal_index"})
)
public class TestCaseResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "model_response_id", nullable = false)
    private ModelResponse modelResponse;

    @Column(name = "ordinal_index", nullable = false)
    private int ordinalIndex;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String stdin = "";

    @Column(name = "expected_output", nullable = false, columnDefinition = "TEXT")
    private String expectedOutput = "";

    @Column(name = "actual_output", columnDefinition = "TEXT")
    private String actualOutput = "";

    @Column(nullable = false)
    private boolean passed;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private CorrectnessStatus status;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "execution_time_ms", nullable = false)
    private long executionTimeMs;

    public Long getId() { return id; }
    public ModelResponse getModelResponse() { return modelResponse; }
    public void setModelResponse(ModelResponse modelResponse) { this.modelResponse = modelResponse; }
    public int getOrdinalIndex() { return ordinalIndex; }
    public void setOrdinalIndex(int ordinalIndex) { this.ordinalIndex = ordinalIndex; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getStdin() { return stdin; }
    public void setStdin(String stdin) { this.stdin = stdin; }
    public String getExpectedOutput() { return expectedOutput; }
    public void setExpectedOutput(String expectedOutput) { this.expectedOutput = expectedOutput; }
    public String getActualOutput() { return actualOutput; }
    public void setActualOutput(String actualOutput) { this.actualOutput = actualOutput; }
    public boolean isPassed() { return passed; }
    public void setPassed(boolean passed) { this.passed = passed; }
    public CorrectnessStatus getStatus() { return status; }
    public void setStatus(CorrectnessStatus status) { this.status = status; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public long getExecutionTimeMs() { return executionTimeMs; }
    public void setExecutionTimeMs(long executionTimeMs) { this.executionTimeMs = executionTimeMs; }
}
