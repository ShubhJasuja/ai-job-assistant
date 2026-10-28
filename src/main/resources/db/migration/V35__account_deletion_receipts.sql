-- Minimal restoration ledger, deliberately without an account foreign key or contact details.
CREATE TABLE account_deletion_receipts (
    id VARCHAR(36) PRIMARY KEY,
    former_user_id BIGINT NOT NULL,
    deleted_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_deletion_receipts_time ON account_deletion_receipts(deleted_at);
