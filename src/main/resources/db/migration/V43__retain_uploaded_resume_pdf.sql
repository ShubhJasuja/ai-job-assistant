-- Preserve the uploaded document separately from editable text. Existing text-only imports remain unchanged.
ALTER TABLE resumes ADD COLUMN original_pdf_content_hash VARCHAR(64);
ALTER TABLE resumes ADD COLUMN original_pdf_sha256 VARCHAR(64);
ALTER TABLE resumes ADD COLUMN original_pdf_pages INTEGER;
CREATE TABLE resume_original_pdfs (
    resume_id BIGINT PRIMARY KEY REFERENCES resumes(id) ON DELETE CASCADE,
    bytes BYTEA NOT NULL,
    CONSTRAINT resume_original_pdf_size CHECK (octet_length(bytes) <= 1000000)
);
