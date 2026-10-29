CREATE TABLE browser_autofill_exports (
 id VARCHAR(36) PRIMARY KEY,
 user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 resume_id BIGINT REFERENCES resumes(id) ON DELETE SET NULL,
 profile_revision BIGINT NOT NULL,
 resume_revision BIGINT NOT NULL,
 payload_hash VARCHAR(64) NOT NULL,
 destination_hash VARCHAR(64) NOT NULL,
 destination_host VARCHAR(255) NOT NULL,
 destination_path VARCHAR(1200) NOT NULL,
 created_at TIMESTAMP WITH TIME ZONE NOT NULL,
 expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
 reported_at TIMESTAMP WITH TIME ZONE,
 reported_filled_fields INTEGER,
 reported_manual_fields INTEGER
);
CREATE INDEX browser_autofill_export_owner_idx ON browser_autofill_exports(user_id,created_at);
