CREATE TABLE job_source_syncs (
  source VARCHAR(160) PRIMARY KEY,
  status VARCHAR(24) NOT NULL,
  consecutive_failures INTEGER NOT NULL DEFAULT 0,
  last_attempt_at TIMESTAMP WITH TIME ZONE,
  last_success_at TIMESTAMP WITH TIME ZONE,
  failure_type VARCHAR(100)
);
ALTER TABLE jobs ADD COLUMN salary_display VARCHAR(1000);
ALTER TABLE jobs ADD COLUMN experience_level VARCHAR(80);
ALTER TABLE jobs ADD COLUMN last_checked_at TIMESTAMP;
CREATE INDEX idx_jobs_source_active ON jobs(source, is_active);
