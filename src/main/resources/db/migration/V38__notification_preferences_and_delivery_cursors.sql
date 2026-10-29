CREATE TABLE notification_preferences (
    user_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    frequency VARCHAR(8) NOT NULL DEFAULT 'OFF',
    reminders BOOLEAN NOT NULL DEFAULT FALSE,
    time_zone VARCHAR(80) NOT NULL DEFAULT 'UTC',
    enabled_at TIMESTAMP WITH TIME ZONE,
    initial_job_id BIGINT NOT NULL DEFAULT 0,
    last_search_id BIGINT NOT NULL DEFAULT 0,
    last_error VARCHAR(200),
    next_run_at TIMESTAMP WITH TIME ZONE NOT NULL,
    next_search_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX notification_preferences_due_idx ON notification_preferences(next_run_at);
CREATE TABLE notification_search_cursors (
    search_id BIGINT PRIMARY KEY REFERENCES workspace_items(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    last_job_id BIGINT NOT NULL
);
CREATE TABLE notification_deliveries (
    id VARCHAR(36) PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    event_key VARCHAR(160) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE(user_id,event_key)
);
CREATE INDEX notification_deliveries_owner_idx ON notification_deliveries(user_id);
CREATE INDEX notification_workspace_due_idx ON workspace_items(user_id,kind,due_date);
CREATE INDEX notification_application_due_idx ON applications(user_id,follow_up_date);
