ALTER TABLE jobs ADD COLUMN country_code VARCHAR(2);
ALTER TABLE jobs ADD COLUMN description_snippet BOOLEAN NOT NULL DEFAULT FALSE;
CREATE INDEX idx_job_country_freshness ON jobs(country_code,is_active,posted_date DESC);
CREATE TABLE job_provider_budgets (
  id VARCHAR(80) PRIMARY KEY,
  used_requests BIGINT NOT NULL DEFAULT 0,
  next_query BIGINT NOT NULL DEFAULT 0,
  next_allowed_at TIMESTAMP WITH TIME ZONE
);
