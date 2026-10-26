ALTER TABLE candidate_profiles ADD COLUMN experience_years INTEGER;
ALTER TABLE candidate_profiles ADD CONSTRAINT ck_experience_years CHECK (experience_years BETWEEN 0 AND 60);
