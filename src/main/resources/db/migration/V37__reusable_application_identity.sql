CREATE TABLE application_identities (
    user_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    revision BIGINT NOT NULL DEFAULT 0,
    full_name VARCHAR(160) NOT NULL,
    email VARCHAR(255) NOT NULL,
    phone VARCHAR(40) NOT NULL DEFAULT '',
    details_json TEXT NOT NULL,
    confirmed_skills_json TEXT NOT NULL,
    default_resume_id BIGINT REFERENCES resumes(id) ON DELETE SET NULL,
    default_resume_hash VARCHAR(64),
    default_resume_revision BIGINT,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
