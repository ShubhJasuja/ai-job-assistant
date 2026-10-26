ALTER TABLE workspace_items ADD COLUMN deleted_at TIMESTAMP;
CREATE INDEX idx_workspace_trash ON workspace_items(user_id,deleted_at) WHERE deleted_at IS NOT NULL;

-- Existing server-authored application snapshots retain their original bytes; populate the existing relational reference.
UPDATE application_drafts d SET resume_id=r.id
FROM resumes r WHERE d.resume_id IS NULL AND d.user_id=r.user_id AND d.snapshot_json IS NOT NULL
AND d.snapshot_json::jsonb->>'resumeId'=r.id::text;
UPDATE application_drafts d SET resume_id=r.id
FROM workspace_items w JOIN resumes r ON r.id=w.resume_id
WHERE d.resume_id IS NULL AND d.user_id=r.user_id AND w.user_id=d.user_id AND d.snapshot_json IS NOT NULL
AND d.snapshot_json::jsonb->>'versionId'=w.id::text;
