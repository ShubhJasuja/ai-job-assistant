ALTER TABLE jobs ADD COLUMN canonical_posting_key VARCHAR(600);
CREATE UNIQUE INDEX uq_job_canonical_posting ON jobs(canonical_posting_key) WHERE canonical_posting_key IS NOT NULL;
CREATE TABLE job_origins (
  id BIGSERIAL PRIMARY KEY,
  job_id BIGINT NOT NULL REFERENCES jobs(id),
  source VARCHAR(255) NOT NULL,
  source_job_id VARCHAR(255) NOT NULL,
  application_url VARCHAR(2048),
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  authoritative BOOLEAN NOT NULL DEFAULT FALSE,
  first_seen_at TIMESTAMP NOT NULL,
  last_seen_at TIMESTAMP,
  CONSTRAINT uq_job_origin_source_id UNIQUE(source,source_job_id)
);
CREATE INDEX idx_origin_job_active ON job_origins(job_id,is_active);
INSERT INTO job_origins(job_id,source,source_job_id,application_url,is_active,authoritative,first_seen_at,last_seen_at)
 SELECT id,source,source_job_id,application_url,is_active,source IN ('greenhouse','lever','ashby'),ingested_at,last_seen_at FROM jobs;
