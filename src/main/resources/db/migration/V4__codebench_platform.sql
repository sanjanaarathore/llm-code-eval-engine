-- V4: CodeBench AI evaluation platform upgrade.
-- Preserves all V1-V3 records and adds honest provenance, strategy/model comparison,
-- per-candidate attempt history, blind review, AI judge, defensive static analysis,
-- hidden/holdout test metadata, benchmark runs/samples (for >2 models and pass@k),
-- and dataset export manifest checksums.

-- 1. Extend eval_task
ALTER TABLE eval_task DROP CONSTRAINT ck_eval_task_status;
ALTER TABLE eval_task ADD CONSTRAINT ck_eval_task_status CHECK (status IN (
    'PENDING', 'GENERATING', 'COMPILING', 'EXECUTING', 'EVALUATED', 'PARTIAL', 'REVIEWED', 'FAILED', 'CANCELLED'
));

ALTER TABLE eval_task ADD COLUMN language VARCHAR(24) DEFAULT 'java' NOT NULL;
ALTER TABLE eval_task ADD COLUMN comparison_mode VARCHAR(24) DEFAULT 'strategy' NOT NULL;
ALTER TABLE eval_task ADD COLUMN provider_a VARCHAR(48) DEFAULT 'legacy' NOT NULL;
ALTER TABLE eval_task ADD COLUMN provider_b VARCHAR(48) DEFAULT 'legacy' NOT NULL;
ALTER TABLE eval_task ADD COLUMN suite_version VARCHAR(64);
ALTER TABLE eval_task ADD COLUMN problem_family VARCHAR(120);
ALTER TABLE eval_task ADD COLUMN blind_review_enabled BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE eval_task ADD COLUMN blind_order_swapped BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE eval_task ADD COLUMN strategy_comparison_excluded BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE eval_task ADD COLUMN duplicate_detected BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE eval_task ADD COLUMN ai_review_enabled BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE eval_task ADD COLUMN repair_enabled BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE eval_task ADD COLUMN git_commit VARCHAR(64);
ALTER TABLE eval_task ADD COLUMN hardware_info VARCHAR(255);

ALTER TABLE eval_task ADD CONSTRAINT ck_eval_task_language CHECK (language IN ('java', 'python', 'cpp', 'javascript', 'go'));
ALTER TABLE eval_task ADD CONSTRAINT ck_eval_task_comparison_mode CHECK (comparison_mode IN ('strategy', 'model', 'demo'));

-- 2. Extend eval_test_cases with categories, visibility, source, verification, and comparison mode
ALTER TABLE eval_test_cases ADD COLUMN category VARCHAR(48) DEFAULT 'standard' NOT NULL;
ALTER TABLE eval_test_cases ADD COLUMN visibility VARCHAR(16) DEFAULT 'VISIBLE' NOT NULL;
ALTER TABLE eval_test_cases ADD COLUMN source VARCHAR(32) DEFAULT 'USER' NOT NULL;
ALTER TABLE eval_test_cases ADD COLUMN verified BOOLEAN DEFAULT TRUE NOT NULL;
ALTER TABLE eval_test_cases ADD COLUMN comparison_mode VARCHAR(24) DEFAULT 'NORMALIZED' NOT NULL;
ALTER TABLE eval_test_cases ADD COLUMN numeric_tolerance DOUBLE PRECISION;

ALTER TABLE eval_test_cases ADD CONSTRAINT ck_test_case_visibility CHECK (visibility IN ('VISIBLE', 'HIDDEN', 'HOLDOUT'));
ALTER TABLE eval_test_cases ADD CONSTRAINT ck_test_case_source CHECK (source IN ('USER', 'CATALOG', 'IMPORTED', 'AI_PROPOSAL'));
ALTER TABLE eval_test_cases ADD CONSTRAINT ck_test_case_comparison CHECK (comparison_mode IN ('EXACT', 'NORMALIZED', 'NUMERIC_TOLERANCE'));

-- 3. Extend model_response with provenance, candidate status, extraction/duplicate tracking
ALTER TABLE model_response DROP CONSTRAINT ck_model_response_status;
ALTER TABLE model_response ADD CONSTRAINT ck_model_response_status CHECK (correctness_status IN (
    'PASSED', 'WRONG_ANSWER', 'UNVERIFIED', 'NOT_RUN', 'EXTRACTION_FAILED',
    'COMPILATION_ERROR', 'RUNTIME_ERROR', 'TIME_LIMIT_EXCEEDED', 'OUTPUT_LIMIT_EXCEEDED', 'EXECUTION_UNAVAILABLE'
));

ALTER TABLE model_response ADD COLUMN provider_id VARCHAR(48);
ALTER TABLE model_response ADD COLUMN returned_model VARCHAR(160);
ALTER TABLE model_response ADD COLUMN model_digest VARCHAR(128);
ALTER TABLE model_response ADD COLUMN strategy_label VARCHAR(32);
ALTER TABLE model_response ADD COLUMN prompt_template_version VARCHAR(64);
ALTER TABLE model_response ADD COLUMN request_id VARCHAR(128);
ALTER TABLE model_response ADD COLUMN finish_reason VARCHAR(64);
ALTER TABLE model_response ADD COLUMN raw_response TEXT;
ALTER TABLE model_response ADD COLUMN normalized_code_hash VARCHAR(64);
ALTER TABLE model_response ADD COLUMN is_duplicate BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE model_response ADD COLUMN candidate_status VARCHAR(32) DEFAULT 'COMPLETED' NOT NULL;
ALTER TABLE model_response ADD COLUMN execution_state VARCHAR(24) DEFAULT 'EXECUTED' NOT NULL;
ALTER TABLE model_response ADD COLUMN attempt_number INTEGER DEFAULT 1 NOT NULL;
ALTER TABLE model_response ADD COLUMN repair_attempt INTEGER DEFAULT 0 NOT NULL;
ALTER TABLE model_response ADD COLUMN measured_memory_bytes BIGINT;
ALTER TABLE model_response ADD COLUMN memory_measurement_method VARCHAR(64);
ALTER TABLE model_response ADD COLUMN cold_start BOOLEAN;

ALTER TABLE model_response ADD CONSTRAINT ck_model_response_candidate_status CHECK (candidate_status IN (
    'PENDING', 'GENERATING', 'COMPLETED', 'FAILED', 'EXTRACTION_FAILED', 'CANCELLED'
));
ALTER TABLE model_response ADD CONSTRAINT ck_model_response_execution_state CHECK (execution_state IN (
    'NOT_RUN', 'EXECUTED', 'UNAVAILABLE', 'FAILED'
));

-- 4. Immutable attempt history per candidate (retries + controlled repairs)
CREATE TABLE candidate_attempts (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    eval_task_id BIGINT NOT NULL,
    variant_label VARCHAR(1) NOT NULL,
    attempt_number INTEGER NOT NULL,
    repair_attempt INTEGER NOT NULL DEFAULT 0,
    is_repair BOOLEAN NOT NULL DEFAULT FALSE,
    provider_id VARCHAR(48),
    model_name VARCHAR(120) NOT NULL,
    returned_model VARCHAR(160),
    model_digest VARCHAR(128),
    strategy_label VARCHAR(32),
    prompt_template_version VARCHAR(64),
    request_id VARCHAR(128),
    finish_reason VARCHAR(64),
    raw_response TEXT,
    extracted_code TEXT,
    source_diff TEXT,
    candidate_status VARCHAR(32) NOT NULL,
    correctness_status VARCHAR(32) NOT NULL,
    error_message TEXT,
    generation_latency_ms BIGINT NOT NULL DEFAULT 0,
    compilation_time_ms BIGINT NOT NULL DEFAULT 0,
    execution_time_ms BIGINT NOT NULL DEFAULT 0,
    prompt_tokens INTEGER,
    completion_tokens INTEGER,
    total_tokens INTEGER,
    passed_test_count INTEGER NOT NULL DEFAULT 0,
    total_test_count INTEGER NOT NULL DEFAULT 0,
    holdout_passed_count INTEGER NOT NULL DEFAULT 0,
    holdout_total_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_candidate_attempts_task FOREIGN KEY (eval_task_id) REFERENCES eval_task (id) ON DELETE CASCADE,
    CONSTRAINT ck_candidate_attempts_variant CHECK (variant_label IN ('A', 'B'))
);

-- 5. Defensive static analysis findings
CREATE TABLE static_analysis_results (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    model_response_id BIGINT NOT NULL,
    tool_name VARCHAR(48) NOT NULL,
    tool_version VARCHAR(48),
    scan_status VARCHAR(24) NOT NULL,
    rule_id VARCHAR(120),
    category VARCHAR(32) NOT NULL,
    severity VARCHAR(24),
    confidence VARCHAR(24),
    file_path VARCHAR(255),
    line_number INTEGER,
    evidence TEXT,
    remediation TEXT,
    fingerprint VARCHAR(64),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_static_analysis_response FOREIGN KEY (model_response_id) REFERENCES model_response (id) ON DELETE CASCADE,
    CONSTRAINT ck_static_analysis_status CHECK (scan_status IN ('COMPLETED', 'UNAVAILABLE', 'FAILED', 'SKIPPED')),
    CONSTRAINT ck_static_analysis_category CHECK (category IN ('SECURITY', 'BUG', 'MAINTAINABILITY', 'STYLE', 'SCAN_STATUS'))
);

-- 6. Optional AI reviewer output (strictly separate from human reviews and deterministic tests)
CREATE TABLE ai_reviews (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    eval_task_id BIGINT NOT NULL,
    judge_provider VARCHAR(48) NOT NULL,
    judge_model VARCHAR(120) NOT NULL,
    self_evaluation_warning BOOLEAN NOT NULL DEFAULT FALSE,
    preferred_variant VARCHAR(32) NOT NULL,
    uncertainty VARCHAR(24),
    readability_a INTEGER,
    maintainability_a INTEGER,
    efficiency_a INTEGER,
    correctness_a INTEGER,
    readability_b INTEGER,
    maintainability_b INTEGER,
    efficiency_b INTEGER,
    correctness_b INTEGER,
    summary_json TEXT,
    raw_response TEXT,
    latency_ms BIGINT NOT NULL DEFAULT 0,
    prompt_tokens INTEGER,
    completion_tokens INTEGER,
    total_tokens INTEGER,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_ai_reviews_task FOREIGN KEY (eval_task_id) REFERENCES eval_task (id) ON DELETE CASCADE,
    CONSTRAINT ck_ai_reviews_preferred CHECK (preferred_variant IN ('A', 'B', 'TIE', 'INSUFFICIENT_EVIDENCE'))
);

-- 7. Extend preference_review for blind review, abstain, per-candidate scores, multi-reviewer support
ALTER TABLE preference_review DROP CONSTRAINT uq_preference_review_task;
ALTER TABLE preference_review DROP CONSTRAINT ck_review_preferred;
ALTER TABLE preference_review ALTER COLUMN preferred_variant SET DATA TYPE VARCHAR(16);
ALTER TABLE preference_review ADD CONSTRAINT ck_review_preferred CHECK (preferred_variant IN ('A', 'B', 'TIE', 'ABSTAIN'));
ALTER TABLE preference_review ADD CONSTRAINT uq_preference_review_task_reviewer UNIQUE (eval_task_id, reviewer_id);

ALTER TABLE preference_review ADD COLUMN is_blind BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE preference_review ADD COLUMN presented_order_swapped BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE preference_review ADD COLUMN is_author_review BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE preference_review ADD COLUMN scores_a_json TEXT;
ALTER TABLE preference_review ADD COLUMN scores_b_json TEXT;

-- 8. Multi-model benchmark runs and independent samples (supports >2 models & pass@k)
CREATE TABLE benchmark_runs (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    name VARCHAR(160) NOT NULL,
    suite_id VARCHAR(64) NOT NULL,
    suite_version VARCHAR(64) NOT NULL,
    language VARCHAR(24) NOT NULL DEFAULT 'java',
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    models_json TEXT NOT NULL,
    samples_per_problem INTEGER NOT NULL DEFAULT 1,
    temperature DOUBLE PRECISION NOT NULL DEFAULT 0.2,
    max_output_tokens INTEGER NOT NULL DEFAULT 1536,
    total_jobs INTEGER NOT NULL DEFAULT 0,
    completed_jobs INTEGER NOT NULL DEFAULT 0,
    failed_jobs INTEGER NOT NULL DEFAULT 0,
    infra_error_jobs INTEGER NOT NULL DEFAULT 0,
    prompt_template_version VARCHAR(64),
    git_commit VARCHAR(64),
    hardware_info VARCHAR(255),
    runtime_image VARCHAR(160),
    estimated_cost_usd DOUBLE PRECISION,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_benchmark_runs_owner FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_benchmark_runs_status CHECK (status IN ('PENDING', 'RUNNING', 'PAUSED', 'COMPLETED', 'CANCELLED', 'FAILED'))
);

CREATE TABLE benchmark_samples (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    benchmark_run_id BIGINT NOT NULL,
    problem_id VARCHAR(64) NOT NULL,
    problem_family VARCHAR(120),
    topic VARCHAR(64),
    difficulty VARCHAR(24),
    language VARCHAR(24) NOT NULL DEFAULT 'java',
    provider_id VARCHAR(48),
    model_name VARCHAR(120) NOT NULL,
    model_digest VARCHAR(128),
    sample_index INTEGER NOT NULL,
    is_repair BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(24) NOT NULL,
    correctness_status VARCHAR(32) NOT NULL,
    compiled BOOLEAN NOT NULL DEFAULT FALSE,
    passed BOOLEAN NOT NULL DEFAULT FALSE,
    passed_test_count INTEGER NOT NULL DEFAULT 0,
    total_test_count INTEGER NOT NULL DEFAULT 0,
    holdout_passed_count INTEGER NOT NULL DEFAULT 0,
    holdout_total_count INTEGER NOT NULL DEFAULT 0,
    generation_latency_ms BIGINT NOT NULL DEFAULT 0,
    queue_wait_ms BIGINT NOT NULL DEFAULT 0,
    compilation_time_ms BIGINT NOT NULL DEFAULT 0,
    execution_time_ms BIGINT NOT NULL DEFAULT 0,
    measured_memory_bytes BIGINT,
    prompt_tokens INTEGER,
    completion_tokens INTEGER,
    total_tokens INTEGER,
    estimated_cost_usd DOUBLE PRECISION,
    error_message TEXT,
    generated_code TEXT,
    cold_start BOOLEAN,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_benchmark_samples_run FOREIGN KEY (benchmark_run_id) REFERENCES benchmark_runs (id) ON DELETE CASCADE
);

-- 9. Dataset export manifest & strict/research tier tracking
ALTER TABLE dataset_exports ADD COLUMN export_tier VARCHAR(24) DEFAULT 'research' NOT NULL;
ALTER TABLE dataset_exports ADD COLUMN manifest_sha256 VARCHAR(64);
ALTER TABLE dataset_exports ADD COLUMN dataset_version VARCHAR(64);
ALTER TABLE dataset_exports ADD CONSTRAINT ck_dataset_exports_tier CHECK (export_tier IN ('strict', 'research'));

-- Indexes
CREATE INDEX idx_candidate_attempts_task ON candidate_attempts (eval_task_id, variant_label, attempt_number DESC);
CREATE INDEX idx_static_analysis_resp ON static_analysis_results (model_response_id, category);
CREATE INDEX idx_ai_reviews_task ON ai_reviews (eval_task_id);
CREATE INDEX idx_benchmark_runs_owner ON benchmark_runs (owner_id, created_at DESC);
CREATE INDEX idx_benchmark_samples_run ON benchmark_samples (benchmark_run_id, problem_id, model_name);
CREATE INDEX idx_eval_task_language_mode ON eval_task (language, execution_mode);
CREATE INDEX idx_eval_task_comparison_mode ON eval_task (comparison_mode);
