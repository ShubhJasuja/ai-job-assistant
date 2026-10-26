ALTER TABLE resumes ADD COLUMN format VARCHAR(16) NOT NULL DEFAULT 'TEXT';
ALTER TABLE resumes ADD COLUMN latex_source TEXT;
ALTER TABLE workspace_items ADD COLUMN original_latex_source TEXT;
ALTER TABLE workspace_items ADD COLUMN latex_source TEXT;
