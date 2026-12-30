package com.evalengine.model;

public enum EvalTaskStatus {
    PENDING,
    GENERATING,
    COMPILING,
    EXECUTING,
    EVALUATED,
    REVIEWED,
    FAILED,
    CANCELLED;

    public boolean isActive() {
        return this == PENDING || this == GENERATING || this == COMPILING || this == EXECUTING;
    }
}
