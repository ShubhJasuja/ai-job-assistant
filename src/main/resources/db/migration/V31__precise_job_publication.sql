ALTER TABLE jobs ADD COLUMN published_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE jobs ADD COLUMN source_created_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE jobs ADD COLUMN publication_basis VARCHAR(20) NOT NULL DEFAULT 'DATE';
-- Retain legacy dates, but do not treat creation/update-derived dates as publication.
UPDATE jobs SET publication_basis = 'CREATED' WHERE source = 'lever';
UPDATE jobs SET publication_basis = 'UNVERIFIED' WHERE source = 'rss';
CREATE INDEX idx_jobs_publication ON jobs (published_at DESC, posted_date DESC, id DESC);
