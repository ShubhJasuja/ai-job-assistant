package com.jobassistant.security;
import org.springframework.jdbc.core.JdbcTemplate;

/** H2 uses ORM DDL; PostgreSQL fixtures separately apply the actual V38 migration. */
public final class NativeNotificationTables {
    public static void create(JdbcTemplate db){
        db.execute("CREATE TABLE IF NOT EXISTS notification_search_cursors(search_id BIGINT PRIMARY KEY REFERENCES workspace_items(id) ON DELETE CASCADE,user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,last_job_id BIGINT NOT NULL)");
        db.execute("CREATE TABLE IF NOT EXISTS notification_deliveries(id VARCHAR(36) PRIMARY KEY,user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,event_key VARCHAR(160) NOT NULL,created_at TIMESTAMP WITH TIME ZONE NOT NULL,UNIQUE(user_id,event_key))");
    }
}
