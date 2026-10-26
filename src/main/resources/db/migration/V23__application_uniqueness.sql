-- Preserve records: fail with a clear remediation requirement if legacy duplicates exist.
DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM applications GROUP BY user_id,job_id HAVING count(*)>1) THEN
        RAISE EXCEPTION 'Duplicate applications require owner-reviewed reconciliation before V23. No records were deleted.';
    END IF;
END $$;
ALTER TABLE applications ADD CONSTRAINT applications_user_job_unique UNIQUE (user_id,job_id);
