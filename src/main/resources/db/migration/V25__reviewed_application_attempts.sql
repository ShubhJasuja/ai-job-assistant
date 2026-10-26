ALTER TABLE application_drafts ADD COLUMN revision BIGINT NOT NULL DEFAULT 0;
ALTER TABLE application_drafts ALTER COLUMN destination_url TYPE VARCHAR(2048);
ALTER TABLE application_drafts ADD COLUMN capability VARCHAR(40);
ALTER TABLE application_drafts ADD COLUMN adapter_id VARCHAR(100);
ALTER TABLE application_drafts ADD COLUMN attempt_id VARCHAR(64);
ALTER TABLE application_drafts ADD COLUMN receipt VARCHAR(500);
ALTER TABLE application_drafts ADD COLUMN result_message VARCHAR(1000);
ALTER TABLE application_drafts ADD COLUMN snapshot_json TEXT;
CREATE UNIQUE INDEX uq_application_draft_user_job ON application_drafts(user_id,job_id) WHERE job_id IS NOT NULL;
CREATE TABLE application_preparation_events (
  id BIGSERIAL PRIMARY KEY,
  draft_id BIGINT NOT NULL REFERENCES application_drafts(id),
  status VARCHAR(40) NOT NULL,
  payload_hash VARCHAR(64),
  attempt_id VARCHAR(64),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_preparation_events_draft ON application_preparation_events(draft_id,id);
ALTER TABLE applications ADD COLUMN submission_method VARCHAR(40);
ALTER TABLE applications ADD COLUMN submission_receipt VARCHAR(500);
