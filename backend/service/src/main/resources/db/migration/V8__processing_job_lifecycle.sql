-- ============================================================
-- V8 - Processing job lifecycle: retries, leases, failure details
-- ============================================================

ALTER TABLE processing_jobs
    ADD COLUMN next_attempt_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN locked_until    TIMESTAMP WITH TIME ZONE,
    ADD COLUMN worker_id       VARCHAR(100),
    ADD COLUMN last_error_code VARCHAR(100),
    ADD COLUMN failed_at       TIMESTAMP WITH TIME ZONE;

UPDATE processing_jobs
SET created_at = COALESCE(created_at, now()),
    updated_at = COALESCE(updated_at, now());

ALTER TABLE processing_jobs
    ALTER COLUMN created_at SET NOT NULL,
    ALTER COLUMN updated_at SET NOT NULL;

CREATE INDEX idx_processing_jobs_status_lease ON processing_jobs (processing_status, locked_until);
