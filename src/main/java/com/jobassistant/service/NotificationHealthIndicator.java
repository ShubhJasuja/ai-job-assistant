package com.jobassistant.service;
import org.springframework.boot.actuate.health.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import java.time.*;

/** Aggregate operational diagnostics only; no addresses, message contents or account identifiers. */
@Component("notificationHealthIndicator")
public class NotificationHealthIndicator implements HealthIndicator {
    private final JdbcTemplate db;private final AccountMailService mail;
    public NotificationHealthIndicator(JdbcTemplate db,AccountMailService mail){this.db=db;this.mail=mail;}
    public Health health(){
        if(!mail.available())return Health.up().withDetail("configured",false).build();
        long failed=db.queryForObject("select count(*) from outbound_emails where deduplication_key like 'notification:%' and state='FAILED' and created_at>=?",Long.class,java.sql.Timestamp.from(Instant.now().minus(Duration.ofDays(1))));
        long overdue=db.queryForObject("select count(*) from notification_preferences where frequency<>'OFF' and next_run_at<?",Long.class,java.sql.Timestamp.from(Instant.now().minus(Duration.ofHours(2))));
        return (failed>0||overdue>0?Health.down():Health.up()).withDetail("configured",true).withDetail("failedLastDay",failed).withDetail("overdueAccounts",overdue).build();
    }
}
