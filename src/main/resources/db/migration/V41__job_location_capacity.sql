-- Official multi-location postings can exceed the original 255-character limit.
-- Existing trigram location search indexes remain usable; no listing is truncated or deleted.
ALTER TABLE jobs ALTER COLUMN location TYPE VARCHAR(4000);
