-- Database hardening constraints and missing composite indexes.
ALTER TABLE eval_task ADD CONSTRAINT ck_eval_task_attempt CHECK (attempt_count >= 1);
ALTER TABLE eval_task ADD CONSTRAINT ck_eval_task_temp_a CHECK (temperature_a >= 0.0 AND temperature_a <= 2.0);
ALTER TABLE eval_task ADD CONSTRAINT ck_eval_task_temp_b CHECK (temperature_b >= 0.0 AND temperature_b <= 2.0);
ALTER TABLE dataset_exports ADD CONSTRAINT ck_dataset_exports_counts CHECK (record_count >= 0 AND warnings_count >= 0);
ALTER TABLE dataset_exports ADD CONSTRAINT ck_dataset_exports_format CHECK (format IN ('dpo', 'sft', 'metadata'));
ALTER TABLE users ADD CONSTRAINT ck_users_theme CHECK (preferred_theme IN ('dark', 'light'));

CREATE INDEX idx_eval_task_created_desc ON eval_task (created_at DESC);
CREATE INDEX idx_eval_task_owner_status_created ON eval_task (owner_id, status, created_at ASC);
CREATE INDEX idx_dataset_exports_created_desc ON dataset_exports (created_at DESC);
