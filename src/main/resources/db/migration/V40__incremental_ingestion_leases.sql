CREATE TABLE job_ingestion_leases (
 source VARCHAR(100) PRIMARY KEY,
 lease_token VARCHAR(36),
 lease_until TIMESTAMP WITH TIME ZONE,
 last_attempt_at TIMESTAMP WITH TIME ZONE,
 last_finished_at TIMESTAMP WITH TIME ZONE,
 next_run_at TIMESTAMP WITH TIME ZONE,
 state VARCHAR(24) NOT NULL DEFAULT 'UNKNOWN',
 elapsed_ms BIGINT,
 fetched INTEGER NOT NULL DEFAULT 0,
 added INTEGER NOT NULL DEFAULT 0,
 updated INTEGER NOT NULL DEFAULT 0,
 skipped INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE job_ingestion_mutex (id INTEGER PRIMARY KEY);
INSERT INTO job_ingestion_mutex(id) VALUES (1);
CREATE TABLE job_refresh_request (
 id INTEGER PRIMARY KEY CHECK(id=1),
 request_id VARCHAR(36),
 requested_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
 state VARCHAR(24) NOT NULL DEFAULT 'IDLE',
 requested_at TIMESTAMP WITH TIME ZONE,
 started_at TIMESTAMP WITH TIME ZONE,
 completed_at TIMESTAMP WITH TIME ZONE,
 lease_token VARCHAR(36),
 lease_until TIMESTAMP WITH TIME ZONE,
 summary_json TEXT,
 error_code VARCHAR(64)
);
INSERT INTO job_refresh_request(id) VALUES(1);
