CREATE INDEX idx_eval_task_owner_created ON eval_task (owner_id, created_at DESC);
CREATE INDEX idx_eval_task_status_created ON eval_task (status, created_at DESC);
CREATE INDEX idx_eval_task_mode ON eval_task (execution_mode);
CREATE INDEX idx_model_response_model_name ON model_response (model_name);
CREATE INDEX idx_model_response_status ON model_response (correctness_status);
CREATE INDEX idx_preference_review_reviewed_at ON preference_review (reviewed_at DESC);
CREATE INDEX idx_preference_review_variant ON preference_review (preferred_variant);
CREATE INDEX idx_dataset_exports_user_created ON dataset_exports (exported_by_id, created_at DESC);
