ALTER TABLE application_drafts ADD COLUMN prepared_at TIMESTAMP;
ALTER TABLE application_drafts ADD COLUMN approval_expires_at TIMESTAMP;
ALTER TABLE application_drafts ADD COLUMN approval_used_at TIMESTAMP;
ALTER TABLE application_drafts ADD COLUMN approval_form_hash VARCHAR(64);
CREATE UNIQUE INDEX uq_application_attempt_id ON application_drafts(attempt_id) WHERE attempt_id IS NOT NULL;
