ALTER TABLE users ADD COLUMN auth_version BIGINT NOT NULL DEFAULT 0;
-- Existing case collisions must be resolved deliberately; never merge or delete accounts automatically.
CREATE UNIQUE INDEX idx_users_email_casefold ON users(lower(email));
CREATE TABLE auth_sessions (
    id VARCHAR(36) PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ
);
CREATE INDEX idx_auth_sessions_user ON auth_sessions(user_id);
CREATE TABLE auth_refresh_tokens (
    token_hash VARCHAR(64) PRIMARY KEY,
    session_id VARCHAR(36) NOT NULL REFERENCES auth_sessions(id) ON DELETE CASCADE,
    consumed_at TIMESTAMPTZ
);
CREATE INDEX idx_auth_refresh_session ON auth_refresh_tokens(session_id);
