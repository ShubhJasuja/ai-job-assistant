CREATE TABLE workspace_items (
 id BIGSERIAL PRIMARY KEY,
 user_id BIGINT NOT NULL REFERENCES users(id),
 kind VARCHAR(32) NOT NULL,
 title VARCHAR(255) NOT NULL,
 content TEXT NOT NULL,
 job_id BIGINT REFERENCES jobs(id),
 resume_id BIGINT REFERENCES resumes(id),
 due_date DATE,
 reviewed BOOLEAN NOT NULL DEFAULT FALSE,
 created_at TIMESTAMP NOT NULL,
 updated_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_workspace_user_kind ON workspace_items(user_id, kind, updated_at DESC);
ALTER TABLE applications ADD COLUMN follow_up_date DATE;
ALTER TABLE applications ADD COLUMN recruiter VARCHAR(255);
ALTER TABLE applications ADD COLUMN tags VARCHAR(500);
CREATE INDEX idx_jobs_active_posted ON jobs(is_active, posted_date DESC, id DESC);
