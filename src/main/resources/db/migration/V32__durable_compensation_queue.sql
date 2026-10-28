ALTER TABLE jobs ADD COLUMN compensation_checked_at TIMESTAMPTZ;
CREATE TABLE job_compensation_tasks (
    job_id BIGINT PRIMARY KEY REFERENCES jobs(id) ON DELETE CASCADE,
    source_job_id VARCHAR(160) NOT NULL,
    source_updated_at TIMESTAMP,
    source_fingerprint VARCHAR(32) NOT NULL,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    checked_at TIMESTAMPTZ,
    attempts INTEGER NOT NULL DEFAULT 0,
    lease_token VARCHAR(36),
    lease_until TIMESTAMPTZ,
    last_result VARCHAR(30)
);
CREATE INDEX idx_compensation_due ON job_compensation_tasks(next_attempt_at,job_id);
CREATE TABLE job_compensation_limits (
    source VARCHAR(40) PRIMARY KEY,
    next_request_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    request_day DATE NOT NULL DEFAULT CURRENT_DATE,
    requests_used INTEGER NOT NULL DEFAULT 0
);
INSERT INTO job_compensation_limits(source) VALUES ('greenhouse');
-- Existing undisclosed postings are eligible without resetting any catalog data.
INSERT INTO job_compensation_tasks(job_id,source_job_id,source_updated_at,source_fingerprint)
SELECT id,source_job_id,source_updated_at,md5(coalesce(description,'')||coalesce(source_updated_at::text,'')||source_job_id) FROM jobs
WHERE source='greenhouse' AND is_active=true AND salary_display IS NULL
ON CONFLICT(job_id) DO NOTHING;
