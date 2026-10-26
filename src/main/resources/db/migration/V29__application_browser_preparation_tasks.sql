ALTER TABLE application_drafts ADD COLUMN active_task_id VARCHAR(64);
ALTER TABLE application_drafts ALTER COLUMN unresolved_fields TYPE TEXT;
CREATE TABLE application_execution_tasks (
    id VARCHAR(64) PRIMARY KEY,
    draft_id BIGINT NOT NULL REFERENCES application_drafts(id),
    payload_hash VARCHAR(64) NOT NULL,
    action VARCHAR(16) NOT NULL,
    status VARCHAR(32) NOT NULL,
    cancelled BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL,
    lease_until TIMESTAMP NOT NULL
);
CREATE INDEX idx_application_execution_queue ON application_execution_tasks(status,created_at);
CREATE INDEX idx_application_execution_draft ON application_execution_tasks(draft_id);
