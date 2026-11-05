ALTER TABLE workspace_items ADD COLUMN generation_key VARCHAR(64);

CREATE INDEX idx_workspace_generated_draft
    ON workspace_items (user_id, generation_key)
    WHERE generation_key IS NOT NULL AND deleted_at IS NULL;
